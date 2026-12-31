CREATE SEQUENCE IF NOT EXISTS case_number START WITH 1001;

CREATE TABLE IF NOT EXISTS loan_case (
    id              varchar(32) PRIMARY KEY,
    municipality    varchar(100) NOT NULL,
    applicant_id    varchar(100) NOT NULL,
    applicant_name  varchar(200) NOT NULL,
    adults          integer NOT NULL CHECK (adults > 0),
    children        integer NOT NULL CHECK (children >= 0),
    housing         varchar(100) NOT NULL,
    income          bigint NOT NULL CHECK (income >= 0),
    expenses        bigint NOT NULL CHECK (expenses >= 0),
    debt            bigint NOT NULL CHECK (debt >= 0),
    requested       bigint NOT NULL CHECK (requested > 0),
    motivation      text NOT NULL,
    status          varchar(40) NOT NULL,
    entry_count     integer NOT NULL CHECK (entry_count > 0),
    version         bigint NOT NULL
);

CREATE INDEX IF NOT EXISTS loan_case_municipality ON loan_case (municipality);
CREATE INDEX IF NOT EXISTS loan_case_applicant ON loan_case (applicant_id);

CREATE TABLE IF NOT EXISTS journal_entry (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    case_id         varchar(32) NOT NULL REFERENCES loan_case (id),
    ordinal         integer NOT NULL CHECK (ordinal > 0),
    type            varchar(40) NOT NULL,
    author          varchar(200) NOT NULL,
    message         text NOT NULL,
    recorded_at     timestamp with time zone NOT NULL,
    UNIQUE (case_id, ordinal)
);
