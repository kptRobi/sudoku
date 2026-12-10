package pl.sudoku;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.random.RandomGenerator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import pl.sudoku.domain.PuzzleGenerator;
import pl.sudoku.domain.SudokuSolver;
import pl.sudoku.domain.TechniqueRater;

@SpringBootApplication
public class SudokuApplication {

    public static void main(String[] args) {
        SpringApplication.run(SudokuApplication.class, args);
    }

    @Bean
    SudokuSolver sudokuSolver() {
        return new SudokuSolver();
    }

    @Bean
    RandomGenerator randomGenerator() {
        return new SecureRandom();
    }

    @Bean
    PuzzleGenerator puzzleGenerator(SudokuSolver solver, RandomGenerator random) {
        return new PuzzleGenerator(solver, random, new TechniqueRater());
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
