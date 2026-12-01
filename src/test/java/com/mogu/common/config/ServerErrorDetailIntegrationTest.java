package com.mogu.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mogu.common.error.GlobalExceptionHandler;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceException;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ServerErrorDetailIntegrationTest {
    private static final String SECRET = "SECRET-ROW-VALUE-7f3a";
    private static final String EMAIL = "leak-check@example.com";
    private static final String CHECK_CONSTRAINT = "common_test_detail_amount_positive";
    private static final String UNIQUE_CONSTRAINT = "common_test_detail_email_unique";
    private static final String INSERT_SQL =
            "INSERT INTO common_test_detail (id, secret, amount, email) " + "VALUES (:id, :secret, :amount, :email)";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6");

    private final DataSource dataSource;
    private final EntityManagerFactory entityManagerFactory;
    private final JdbcClient jdbc;
    private final GlobalExceptionHandler exceptionHandler;

    @Autowired
    ServerErrorDetailIntegrationTest(
            DataSource dataSource,
            EntityManagerFactory entityManagerFactory,
            JdbcClient jdbc,
            GlobalExceptionHandler exceptionHandler) {
        this.dataSource = dataSource;
        this.entityManagerFactory = entityManagerFactory;
        this.jdbc = jdbc;
        this.exceptionHandler = exceptionHandler;
    }

    @BeforeEach
    void createTable() {
        jdbc.sql("""
            CREATE TABLE common_test_detail (
                id int PRIMARY KEY,
                secret text NOT NULL,
                amount int CONSTRAINT common_test_detail_amount_positive CHECK (amount > 0),
                email text CONSTRAINT common_test_detail_email_unique UNIQUE
            )
            """).update();
    }

    @AfterEach
    void dropTable() {
        jdbc.sql("DROP TABLE IF EXISTS common_test_detail").update();
    }

    @Test
    @DisplayName("공통 설정이 앱 데이터 소스의 서버 오류 상세 출력을 비활성화한다")
    void disablesServerErrorDetailOnApplicationDataSource() throws SQLException {
        // given
        var hikari = dataSource.unwrap(HikariDataSource.class);

        // when
        Object property = hikari.getDataSourceProperties().get("logServerErrorDetail");

        // then
        assertThat(property).isNotNull().hasToString("false");
    }

    @Test
    @DisplayName("체크 제약 위반은 행 값을 숨기고 제약 이름과 SQLState를 보존한다")
    void checkViolationOmitsRowValuesAndPreservesDiagnostics() {
        // given
        int invalidAmount = -1;

        // when
        var exception = violateConstraint(1, SECRET, invalidAmount);

        // then
        assertRedacted(exception, "23514");
        assertThat(messages(exception)).contains(CHECK_CONSTRAINT);
    }

    @Test
    @DisplayName("널 금지 제약 위반은 행 값을 숨기고 SQLState를 보존한다")
    void notNullViolationOmitsRowValuesAndPreservesSqlState() {
        // given
        String missingSecret = null;

        // when
        var exception = violateConstraint(1, missingSecret, 1);

        // then
        assertRedacted(exception, "23502");
    }

    @Test
    @DisplayName("고유 제약 위반은 키와 이메일 값을 숨기고 제약 이름과 SQLState를 보존한다")
    void uniqueViolationOmitsKeyValuesAndPreservesDiagnostics() {
        // given
        insertExistingRow();

        // when
        var exception = violateConstraint(2, SECRET, 1);

        // then
        assertRedacted(exception, "23505");
        assertThat(messages(exception)).contains(UNIQUE_CONSTRAINT).doesNotContain("Key (");
    }

    @Test
    @DisplayName("Hibernate와 공통 오류 처리기 로그는 행 값을 숨기고 Hibernate SQLState를 남긴다")
    void logsOmitRowValuesAndPreserveHibernateSqlStates(CapturedOutput output) {
        // given
        insertExistingRow();

        // when
        var check = violateConstraint(2, SECRET, -1);
        var notNull = violateConstraint(2, null, 1);
        var unique = violateConstraint(2, SECRET, 1);
        exceptionHandler.handleUnexpectedException(check);
        exceptionHandler.handleUnexpectedException(notNull);
        exceptionHandler.handleUnexpectedException(unique);

        // then
        assertThat(output.getAll())
                .contains("Unexpected exception", CHECK_CONSTRAINT, UNIQUE_CONSTRAINT)
                .doesNotContain(SECRET, EMAIL, "Failing row contains", "Key (");
        var hibernateLogs = output.getAll()
                .lines()
                .filter(line -> line.contains("org.hibernate.orm.jdbc.error"))
                .toList();
        for (String sqlState : List.of("23514", "23502", "23505")) {
            assertThat(hibernateLogs).anySatisfy(line -> assertThat(line).contains("SQLState", sqlState));
        }
    }

    @Test
    @DisplayName("상세 출력 속성을 지정하지 않은 별도 JDBC 연결은 같은 체크 위반의 행 값을 노출한다")
    void defaultJdbcConnectionExposesRowValues() throws SQLException {
        // given
        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var statement = connection.prepareStatement(
                        "INSERT INTO common_test_detail (id, secret, amount, email) VALUES (?, ?, ?, ?)")) {
            statement.setInt(1, 1);
            statement.setString(2, SECRET);
            statement.setInt(3, -1);
            statement.setString(4, EMAIL);

            // when
            var exception = assertThrows(SQLException.class, statement::executeUpdate);

            // then
            assertThat(exception.getMessage()).contains(SECRET, EMAIL, "Failing row contains", CHECK_CONSTRAINT);
            assertThat(exception.getSQLState()).isEqualTo("23514");
        }
    }

    private PersistenceException violateConstraint(int id, String secret, int amount) {
        try (var entityManager = entityManagerFactory.createEntityManager()) {
            var transaction = entityManager.getTransaction();
            transaction.begin();
            try {
                return assertThrows(
                        PersistenceException.class,
                        () -> entityManager
                                .createNativeQuery(INSERT_SQL)
                                .setParameter("id", id)
                                .setParameter("secret", secret)
                                .setParameter("amount", amount)
                                .setParameter("email", EMAIL)
                                .executeUpdate());
            } finally {
                if (transaction.isActive()) {
                    transaction.rollback();
                }
            }
        }
    }

    private void insertExistingRow() {
        jdbc.sql("INSERT INTO common_test_detail (id, secret, amount, email) " + "VALUES (1, :secret, 1, :email)")
                .param("secret", SECRET)
                .param("email", EMAIL)
                .update();
    }

    private void assertRedacted(Throwable exception, String sqlState) {
        assertThat(messages(exception)).doesNotContain(SECRET, EMAIL, "Failing row contains");
        assertThat(causes(exception).stream()
                        .filter(SQLException.class::isInstance)
                        .map(SQLException.class::cast)
                        .map(SQLException::getSQLState)
                        .toList())
                .contains(sqlState);
    }

    private String messages(Throwable exception) {
        return causes(exception).stream()
                .map(cause -> String.valueOf(cause.getMessage()))
                .collect(Collectors.joining("\n"));
    }

    private List<Throwable> causes(Throwable exception) {
        var causes = new ArrayList<Throwable>();
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            causes.add(cause);
        }
        return causes;
    }
}
