package pl.sudoku.game;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import pl.sudoku.domain.Difficulty;

/** Runs against a real PostgreSQL in Docker; skipped automatically when Docker is not available. */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PostgresPersistenceIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    GameService service;

    @Autowired
    GameRepository games;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void flywayAppliedTheMigrationsAndHibernateValidatesTheSchema() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true", Integer.class);

        assertThat(applied).isGreaterThanOrEqualTo(1);
    }

    @Test
    void storesAndReloadsAGame() {
        Game started = service.start(Difficulty.MEDIUM);

        Game reloaded = games.findById(started.getId()).orElseThrow();

        assertThat(reloaded.board()).isEqualTo(started.board());
        assertThat(reloaded.getStatus()).isEqualTo(GameStatus.IN_PROGRESS);
        assertThat(reloaded.board().filledCount()).isEqualTo(Difficulty.MEDIUM.targetClues());
    }

    @Test
    void persistsMovesAndHints() {
        Game started = service.start(Difficulty.EASY);

        service.hint(started.getId());

        Game reloaded = games.findById(started.getId()).orElseThrow();
        assertThat(reloaded.getHintsUsed()).isEqualTo(1);
        assertThat(reloaded.board().filledCount()).isEqualTo(Difficulty.EASY.targetClues() + 1);
    }
}
