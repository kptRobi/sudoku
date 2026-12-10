package pl.sudoku.game;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The history table is quoted because Flyway creates it with a lower-case name, which H2 would
 * otherwise not find. The schema comes from Flyway migrations; Hibernate only validates it ({@code ddl-auto: validate}),
 * so a successful context start already proves that the entities match the migrated tables.
 */
@SpringBootTest
class SchemaMigrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everyMigrationWasAppliedSuccessfully() {
        List<Boolean> results = jdbc.queryForList("select \"success\" from \"flyway_schema_history\"", Boolean.class);

        assertThat(results).isNotEmpty().containsOnly(true);
    }

    @Test
    void gamesTableIsCreatedByTheFirstMigration() {
        String description = jdbc.queryForObject(
                "select \"description\" from \"flyway_schema_history\" where \"version\" = '1'", String.class);

        assertThat(description).isEqualTo("create games");
    }
}
