CREATE TABLE account (
    number   VARCHAR(20)    PRIMARY KEY,
    balance  NUMERIC(19, 2) NOT NULL,
    status   VARCHAR(20)    NOT NULL
);