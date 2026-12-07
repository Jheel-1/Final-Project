import edu.studentplanner.data.Sql;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/** Measures only the guarded, disposable MySQL instance on localhost:3308. */
public class Benchmark {
    static final int ROUNDS=5, WARMUP=20, SAMPLES=100;
    static final List<String> TABLES=List.of("app_user","course","enrollment","assignment","study_session","study_goal");
    static final Pattern ACTUAL=Pattern.compile("actual time=[0-9.eE+-]+\\.\\.([0-9.eE+-]+)");
    static final StringBuilder CSV=new StringBuilder("query,round,state,metric,sample,user_id,milliseconds,result_rows\n");
    record Query(String name,String table,String index,String columns,String sql) {}
    record Stats(List<Double> client,List<Double> server,String plan) {}
    static Connection connection;
    static LocalDate monday;
    static long blackhole;
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);
        try(Connection opened=DriverManager.getConnection("jdbc:mysql://127.0.0.1:3308/studyspace?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true","studyspace","studyspace_demo")) {
            connection=opened;
            if(!scalar("SELECT purpose FROM benchmark_guard WHERE id=1").equals("studyspace-docs-benchmark")) throw new IllegalStateException("Refusing to benchmark an unmarked database");
            monday=LocalDate.parse(scalar("SELECT MIN(week_start) FROM study_goal"));
            var report=new StringBuilder("STUDYSPACE - INDEX PERFORMANCE MEASUREMENTS\n\n");
            report.append("Measured: ").append(ZonedDateTime.now(ZoneId.of("America/New_York"))).append('\n');
            report.append("Database: MySQL ").append(scalar("SELECT VERSION()"));
            report.append("; isolation: ").append(scalar("SELECT @@transaction_isolation")).append('\n');
            report.append("Host client: ").append(System.getProperty("os.name")).append("; Java ").append(System.getProperty("java.version")).append('\n');
            report.append("Engine: InnoDB; containerized Linux MySQL on Docker Desktop; loopback TCP port 3308.\n");
            report.append("Buffer pool bytes: ").append(scalar("SELECT @@innodb_buffer_pool_size")).append('\n');
            report.append("ddl.sql SHA-256: ").append(sha("ddl.sql")).append('\n');
            report.append("data.sql SHA-256: ").append(sha("data.sql")).append('\n');
            report.append("Sql.java SHA-256: ").append(sha("src/main/java/edu/studentplanner/data/Sql.java")).append("\n\n");
            report.append("POPULATED DATA (unchanged throughout measurement)\n");
            Map<String,String> initialCounts=new LinkedHashMap<>();
            for(String table:TABLES){String count=scalar("SELECT COUNT(*) FROM "+table);initialCounts.put(table,count);report.append(table).append(": ").append(count).append(" rows\n");}
            report.append("The separate benchmark_guard table identifies the disposable test instance; it is not part of the application schema.\n\n");
            report.append("METHOD\n");
            report.append("The benchmark uses the exact Sql.DEADLINES and Sql.SESSIONS statements from the app.\n");
            report.append("Each query is measured over 5 paired rounds, 100 samples per condition per round (500 samples per condition).\n");
            report.append("Odd rounds run BEFORE then AFTER; even rounds run AFTER then BEFORE to reduce order bias.\n");
            report.append("BEFORE: physically DROP only the named extra index. AFTER: physically CREATE that index.\n");
            report.append("Primary, unique, and foreign-key supporting indexes remain in both conditions. No FORCE INDEX / IGNORE INDEX hints are used.\n");
            report.append("ANALYZE TABLE refreshes statistics after each change. Each phase has 20 untimed executions to warm caches.\n");
            report.append("Users 1 through 100 are cycled identically in both conditions; dates are the same populated demo week.\n");
            report.append("JDBC wall time includes execution, fetching every column of every row, and closing the result set; it excludes connection setup, binding, and preparation.\n");
            report.append("EXPLAIN ANALYZE server time is the completion time of the root iterator (milliseconds), measured separately. It includes instrumentation overhead.\n");
            report.append("Values are real observations, not estimates. Tiny data sets and local TCP latency can make JDBC differences noisy.\n");
            report.append("Raw per-sample evidence: docs/perf-samples.csv. Queries always returned 7 rows for each seeded student.\n\n");
            for(Query query:List.of(new Query("DEADLINES","assignment","idx_assignment_user_due","user_id, due_at, id",Sql.DEADLINES),new Query("SESSIONS","study_session","idx_session_user_start","user_id, starts_at, id",Sql.SESSIONS))) {
                List<Double> beforeClient=new ArrayList<>(),afterClient=new ArrayList<>(),beforeServer=new ArrayList<>(),afterServer=new ArrayList<>();
                String beforePlan="",afterPlan="";
                try {
                    for(int round=1;round<=ROUNDS;round++) {
                        for(boolean indexed:round%2==1?new boolean[]{false,true}:new boolean[]{true,false}) {
                            changeIndex(query,indexed);
                            Stats stats=measure(query,round,indexed);
                            (indexed?afterClient:beforeClient).addAll(stats.client());
                            (indexed?afterServer:beforeServer).addAll(stats.server());
                            if(indexed)afterPlan=stats.plan();else beforePlan=stats.plan();
                        }
                    }
                }finally{changeIndex(query,true);}
                report.append("============================================================\n");
                report.append(query.name()).append(" - /schedule (GET /api/schedule)\n\n");
                report.append("Index statement:\nCREATE INDEX ").append(query.index()).append(" ON ").append(query.table()).append('(').append(query.columns()).append(");\n\n");
                report.append("Affected application query (JDBC placeholders):\n").append(query.sql().strip()).append(";\n\n");
                report.append("Bindings: user_id = 1..100; start = ").append(monday).append(" 00:00:00 inclusive; end = ").append(monday.plusWeeks(1)).append(" 00:00:00 exclusive.\n\n");
                report.append("TIME CONSUMPTION BEFORE AND AFTER ADDING THE INDEX (milliseconds)\n");
                report.append(String.format("%-30s %14s %14s%n","Metric","BEFORE","AFTER"));
                row(report,"JDBC wall-time median",median(beforeClient),median(afterClient));
                row(report,"JDBC wall-time mean",mean(beforeClient),mean(afterClient));
                row(report,"JDBC wall-time p95",percentile(beforeClient,.95),percentile(afterClient,.95));
                row(report,"Server root-time median",median(beforeServer),median(afterServer));
                row(report,"Server root-time mean",mean(beforeServer),mean(afterServer));
                row(report,"Server root-time p95",percentile(beforeServer,.95),percentile(afterServer,.95));
                report.append(String.format("Server median change: %.1f%% faster with the index (negative means slower).%n",100*(median(beforeServer)-median(afterServer))/median(beforeServer)));
                report.append("\nRepresentative EXPLAIN ANALYZE, user 1, BEFORE:\n").append(beforePlan).append('\n');
                report.append("Representative EXPLAIN ANALYZE, user 1, AFTER:\n").append(afterPlan).append('\n');
                report.append("Interpretation: the leading user_id equality and the following datetime range support the weekly lookup.\n");
                report.append("The index also aligns with ORDER BY datetime,id. Inspect the actual plans above for range scans and sorting changes.\n\n");
                System.out.printf("%s: median server %.6f -> %.6f ms; JDBC %.6f -> %.6f ms%n",query.name(),median(beforeServer),median(afterServer),median(beforeClient),median(afterClient));
            }
            for(String table:TABLES)if(!initialCounts.get(table).equals(scalar("SELECT COUNT(*) FROM "+table)))throw new AssertionError("Rows changed during benchmark: "+table);
            report.append("LIMITATIONS AND REPRODUCTION\n");
            report.append("This is a warm-cache demonstration over the submitted data, not a production capacity test.\n");
            report.append("Absolute times depend on hardware, Docker resources, scheduling, and cache state; do not extrapolate these percentages to larger workloads.\n");
            report.append("Both indexes were restored and all six application table row counts were unchanged. The working planner database was never altered.\n");
            report.append("From the project root with Docker running, Java 17+, Maven, and the local JDBC dependency available:\n");
            report.append("  powershell -NoProfile -ExecutionPolicy Bypass -File tools/benchmark.ps1\n");
            report.append("The script creates the isolated database from ddl.sql/data.sql, compiles Sql.java, writes perf.txt and raw CSV, then removes only the benchmark containers.\n");
            report.append("Sources: MySQL 8.4 EXPLAIN and Multiple-Column Indexes manuals, consulted 2026-12-02:\n");
            report.append("  https://dev.mysql.com/doc/refman/8.4/en/explain.html\n  https://dev.mysql.com/doc/refman/8.4/en/multiple-column-indexes.html\n");
            Files.writeString(Path.of("perf.txt"),report.toString(),StandardCharsets.UTF_8);
            Files.writeString(Path.of("docs/perf-samples.csv"),CSV.toString(),StandardCharsets.UTF_8);
            System.out.println("Wrote perf.txt and docs/perf-samples.csv; row counts unchanged and indexes restored.");
        }
    }
    static Stats measure(Query query,int round,boolean indexed)throws Exception{
        List<Double> client=new ArrayList<>(),server=new ArrayList<>();String plan;
        try(PreparedStatement statement=connection.prepareStatement(query.sql());PreparedStatement explain=connection.prepareStatement("EXPLAIN ANALYZE "+query.sql())){
            for(int i=0;i<WARMUP;i++){bind(statement,i+1);consume(statement);}
            for(int i=0;i<SAMPLES;i++){
                bind(statement,i+1);long started=System.nanoTime();int rows=consume(statement);double ms=(System.nanoTime()-started)/1_000_000.0;
                if(rows!=7)throw new AssertionError("Unexpected row count "+rows+" for "+query.name());client.add(ms);sample(query,round,indexed,"jdbc",i+1,ms,rows);
            }
            bind(explain,1);plan=explain(explain);
            for(int i=0;i<WARMUP;i++){bind(explain,i+1);explain(explain);}
            for(int i=0;i<SAMPLES;i++){
                bind(explain,i+1);String text=explain(explain);Matcher matcher=ACTUAL.matcher(text);if(!matcher.find())throw new IllegalStateException("Missing root timing: "+text);
                double ms=Double.parseDouble(matcher.group(1));server.add(ms);sample(query,round,indexed,"explain_analyze",i+1,ms,7);
            }
        }
        return new Stats(client,server,plan);
    }
    static int consume(PreparedStatement statement)throws Exception{
        int count=0;try(ResultSet rows=statement.executeQuery()){int columns=rows.getMetaData().getColumnCount();while(rows.next()){count++;for(int c=1;c<=columns;c++){Object value=rows.getObject(c);if(value!=null)blackhole+=value.hashCode();}}}return count;
    }
    static void bind(PreparedStatement statement,long user)throws Exception{statement.setLong(1,user);statement.setObject(2,monday.atStartOfDay());statement.setObject(3,monday.plusWeeks(1).atStartOfDay());}
    static String explain(PreparedStatement statement)throws Exception{StringBuilder text=new StringBuilder();try(ResultSet rows=statement.executeQuery()){while(rows.next())text.append(rows.getString(1)).append('\n');}return text.toString();}
    static String scalar(String sql)throws Exception{try(Statement statement=connection.createStatement();ResultSet rows=statement.executeQuery(sql)){if(!rows.next())throw new IllegalStateException(sql);return rows.getString(1);}}
    static boolean exists(Query q)throws Exception{try(ResultSet rows=connection.getMetaData().getIndexInfo("studyspace",null,q.table(),false,false)){while(rows.next())if(q.index().equals(rows.getString("INDEX_NAME")))return true;}return false;}
    static void changeIndex(Query q,boolean wanted)throws Exception{
        boolean current=exists(q);try(Statement statement=connection.createStatement()){
            if(wanted&&!current)statement.execute("CREATE INDEX "+q.index()+" ON "+q.table()+"("+q.columns()+")");
            if(!wanted&&current)statement.execute("DROP INDEX "+q.index()+" ON "+q.table());
            statement.execute("ANALYZE TABLE course, "+q.table());
        }
    }
    static void sample(Query query,int round,boolean indexed,String metric,int sample,double ms,int rows){CSV.append(String.format("%s,%d,%s,%s,%d,%d,%.9f,%d%n",query.name(),round,indexed?"after":"before",metric,sample,sample,ms,rows));}
    static double median(List<Double> data){List<Double> copy=new ArrayList<>(data);Collections.sort(copy);int n=copy.size();return (copy.get((n-1)/2)+copy.get(n/2))/2;}
    static double percentile(List<Double> data,double fraction){List<Double> copy=new ArrayList<>(data);Collections.sort(copy);return copy.get((int)Math.ceil(copy.size()*fraction)-1);}
    static double mean(List<Double> data){return data.stream().mapToDouble(Double::doubleValue).average().orElseThrow();}
    static void row(StringBuilder report,String label,double before,double after){report.append(String.format("%-30s %14.6f %14.6f%n",label,before,after));}
    static String sha(String file)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(Path.of(file))));}
}