package edu.studentplanner.data;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC PreparedStatements; JdbcTemplate manages connections and transactions only. */
@Repository
public class Database {
    private final JdbcTemplate jdbc;
    public Database(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public List<Map<String, Object>> rows(String sql, Object... parameters) {
        return jdbc.execute((ConnectionCallback<List<Map<String, Object>>>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bind(statement, parameters);
                try (ResultSet result = statement.executeQuery()) {
                    List<Map<String, Object>> rows = new ArrayList<>();
                    while (result.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (int i = 1; i <= result.getMetaData().getColumnCount(); i++) {
                            Object value = result.getObject(i);
                            if (value instanceof Timestamp timestamp) value = timestamp.toLocalDateTime();
                            if (value instanceof java.sql.Date date) value = date.toLocalDate();
                            row.put(result.getMetaData().getColumnLabel(i), value);
                        }
                        rows.add(row);
                    }
                    return rows;
                }
            }
        });
    }
    public Map<String, Object> one(String sql, Object... parameters) {
        List<Map<String, Object>> rows = rows(sql, parameters);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }
    public int update(String sql, Object... parameters) {
        return jdbc.execute((ConnectionCallback<Integer>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bind(statement, parameters);
                return statement.executeUpdate();
            }
        });
    }
    public long insert(String sql, Object... parameters) {
        return jdbc.execute((ConnectionCallback<Long>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                bind(statement, parameters);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) throw new java.sql.SQLException("No generated identifier");
                    return keys.getLong(1);
                }
            }
        });
    }
    private void bind(PreparedStatement statement, Object[] parameters) throws java.sql.SQLException {
        for (int i = 0; i < parameters.length; i++) statement.setObject(i + 1, parameters[i]);
    }
}
