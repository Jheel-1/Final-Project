-- Only the isolated benchmark container loads this marker. It is not an app entity.
USE studyspace;
CREATE TABLE benchmark_guard (id INT PRIMARY KEY, purpose VARCHAR(80) NOT NULL);
INSERT INTO benchmark_guard VALUES (1, 'studyspace-docs-benchmark');
