-- Studyspace schema. Run once in an empty MySQL 8.0.16+ database.
CREATE DATABASE IF NOT EXISTS studyspace CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE studyspace;

CREATE TABLE app_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(40) NOT NULL UNIQUE,
    email VARCHAR(254) NOT NULL UNIQUE,
    display_name VARCHAR(80) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE course (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    code VARCHAR(20) NOT NULL,
    title VARCHAR(120) NOT NULL,
    instructor VARCHAR(80) NOT NULL,
    term VARCHAR(40) NOT NULL,
    credits TINYINT NOT NULL,
    color CHAR(7) NOT NULL,
    meeting_days VARCHAR(32) NOT NULL,
    meeting_time VARCHAR(40) NOT NULL,
    location VARCHAR(120) NOT NULL,
    UNIQUE KEY uq_course_offering (code, term),
    CHECK (credits BETWEEN 1 AND 6)
) ENGINE=InnoDB;

CREATE TABLE enrollment (
    user_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    enrolled_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, course_id),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    FOREIGN KEY (course_id) REFERENCES course(id)
) ENGINE=InnoDB;

CREATE TABLE assignment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    notes VARCHAR(2000) NOT NULL DEFAULT '',
    due_at DATETIME NOT NULL,
    priority VARCHAR(10) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(16) NOT NULL DEFAULT 'TODO',
    estimated_minutes INT NOT NULL DEFAULT 60,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id, course_id) REFERENCES enrollment(user_id, course_id),
    CHECK (priority IN ('LOW','MEDIUM','HIGH')),
    CHECK (status IN ('TODO','IN_PROGRESS','DONE')),
    CHECK (estimated_minutes BETWEEN 5 AND 2400)
) ENGINE=InnoDB;

CREATE TABLE study_session (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    starts_at DATETIME NOT NULL,
    duration_minutes INT NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    notes VARCHAR(2000) NOT NULL DEFAULT '',
    FOREIGN KEY (user_id, course_id) REFERENCES enrollment(user_id, course_id),
    CHECK (duration_minutes BETWEEN 15 AND 480)
) ENGINE=InnoDB;

CREATE TABLE study_goal (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    week_start DATE NOT NULL,
    target_minutes INT NOT NULL,
    UNIQUE KEY uq_goal_user_week (user_id, week_start),
    FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CHECK (target_minutes BETWEEN 30 AND 6000),
    CHECK (WEEKDAY(week_start) = 0)
) ENGINE=InnoDB;

-- Query-specific indexes, in addition to PK/UNIQUE/FK supporting indexes.
CREATE INDEX idx_assignment_user_due ON assignment(user_id, due_at, id);
CREATE INDEX idx_session_user_start ON study_session(user_id, starts_at, id);
