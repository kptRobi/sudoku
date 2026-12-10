-- Schema of the games table (see pl.sudoku.game.Game). Written to run on both H2 and PostgreSQL.
CREATE TABLE games (
    id            UUID                     NOT NULL,
    difficulty    VARCHAR(16)              NOT NULL,
    status        VARCHAR(16)              NOT NULL,
    puzzle        VARCHAR(81)              NOT NULL,
    solution      VARCHAR(81)              NOT NULL,
    current_board VARCHAR(81)              NOT NULL,
    hints_used    INTEGER                  NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    version       BIGINT                   NOT NULL,
    CONSTRAINT pk_games PRIMARY KEY (id)
);
