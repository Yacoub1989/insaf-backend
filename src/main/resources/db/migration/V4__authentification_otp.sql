
-- Ajouter la colonne NNI si elle n'existe pas

SET @sql = (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE militant_reference ADD COLUMN nni VARCHAR(10) NULL',
        'SELECT 1'
    )
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'militant_reference'
      AND COLUMN_NAME = 'nni'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- Ajouter la contrainte unique sur le NNI

SET @sql = (
    SELECT IF(
        COUNT(*) = 0,
        'ALTER TABLE militant_reference ADD CONSTRAINT uk_militant_nni UNIQUE (nni)',
        'SELECT 1'
    )
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'militant_reference'
      AND INDEX_NAME = 'uk_militant_nni'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;


-- Creer la table OTP si elle n'existe pas

CREATE TABLE IF NOT EXISTS auth_otp (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    reference VARCHAR(36) NOT NULL UNIQUE,

    militant_id BIGINT NOT NULL,

    otp VARCHAR(6) NOT NULL,

    date_creation DATETIME(3) NOT NULL,

    date_expiration DATETIME(3) NOT NULL,

    tentatives INT NOT NULL DEFAULT 0,

    utilise BOOLEAN NOT NULL DEFAULT FALSE,

    CONSTRAINT fk_otp_militant
        FOREIGN KEY (militant_id)
        REFERENCES militant_reference(id),

    INDEX idx_otp_militant_date (
        militant_id,
        date_creation
    )
);
