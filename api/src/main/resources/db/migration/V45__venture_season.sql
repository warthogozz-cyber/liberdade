-- Season period (plan 12.2): monthly (default) or bounded season up to 366 days.
ALTER TABLE ventures
    ADD COLUMN period_kind      text NOT NULL DEFAULT 'MONTHLY' CHECK (period_kind IN ('MONTHLY', 'SEASON')),
    ADD COLUMN season_starts_on date NULL,
    ADD COLUMN season_ends_on   date NULL,
    ADD CONSTRAINT ventures_season_dates CHECK (
        (period_kind = 'SEASON'
            AND season_starts_on IS NOT NULL
            AND season_ends_on IS NOT NULL
            AND season_ends_on >= season_starts_on
            AND season_ends_on - season_starts_on <= 366)
        OR (period_kind = 'MONTHLY'
            AND season_starts_on IS NULL
            AND season_ends_on IS NULL)
    );
