CREATE TABLE donateur_externe (
    id BIGINT NOT NULL AUTO_INCREMENT,

    telephone VARCHAR(8) NOT NULL,
    nni VARCHAR(10) DEFAULT NULL,

    nom VARCHAR(120) DEFAULT NULL,
    prenom VARCHAR(120) DEFAULT NULL,

    carte_identite_recto VARCHAR(500) DEFAULT NULL,
    carte_identite_verso VARCHAR(500) DEFAULT NULL,

    statut_verification VARCHAR(30)
        NOT NULL DEFAULT 'INCOMPLET',

    motif_rejet VARCHAR(500) DEFAULT NULL,

    valide_par BIGINT DEFAULT NULL,
    date_validation DATETIME(3) DEFAULT NULL,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),

    CONSTRAINT uk_donateur_telephone
        UNIQUE (telephone),

    CONSTRAINT uk_donateur_nni
        UNIQUE (nni),

    CONSTRAINT fk_donateur_validateur
        FOREIGN KEY (valide_par)
        REFERENCES utilisateur(id),

    CONSTRAINT chk_donateur_statut
        CHECK (statut_verification IN (
            'INCOMPLET',
            'EN_ATTENTE_VALIDATION',
            'VALIDE',
            'REJETE',
            'SUSPENDU'
        )),

    INDEX idx_donateur_statut (statut_verification)

) ENGINE=InnoDB
DEFAULT CHARSET=utf8mb4
COLLATE=utf8mb4_unicode_ci;


ALTER TABLE utilisateur
    DROP CHECK chk_utilisateur_role,

    ADD COLUMN donateur_id BIGINT DEFAULT NULL,

    ADD CONSTRAINT fk_utilisateur_donateur
        FOREIGN KEY (donateur_id)
        REFERENCES donateur_externe(id),

    ADD CONSTRAINT uk_utilisateur_donateur
        UNIQUE (donateur_id),

    ADD CONSTRAINT chk_utilisateur_role
        CHECK (role IN (
            'ADMIN',
            'MILITANT',
            'FINANCE',
            'CONTROLE',
            'DONATEUR'
        )),

    ADD CONSTRAINT chk_utilisateur_identite
        CHECK (
            (donateur_id IS NULL OR militant_id IS NULL)
            AND
            (
                (role = 'DONATEUR'
                    AND donateur_id IS NOT NULL)
                OR
                (role <> 'DONATEUR'
                    AND donateur_id IS NULL)
            )
        );


        ALTER TABLE don
            ADD COLUMN donateur_id BIGINT DEFAULT NULL,

            ADD CONSTRAINT fk_don_donateur
                FOREIGN KEY (donateur_id)
                REFERENCES donateur_externe(id),

            ADD CONSTRAINT chk_don_identite
                CHECK (
                    militant_id IS NULL
                    OR donateur_id IS NULL
                );

                ALTER TABLE transaction_don

                    MODIFY COLUMN militant_id BIGINT DEFAULT NULL,

                    ADD COLUMN donateur_id BIGINT DEFAULT NULL,

                    ADD CONSTRAINT fk_transaction_don_donateur
                        FOREIGN KEY (donateur_id)
                        REFERENCES donateur_externe(id),

                    ADD CONSTRAINT uq_transaction_donateur_idempotence
                        UNIQUE (donateur_id, cle_idempotence),

                    ADD INDEX ix_transaction_donateur_historique
                        (donateur_id, cree_le, id),

                    ADD CONSTRAINT chk_transaction_don_identite
                        CHECK (
                            (
                                militant_id IS NOT NULL
                                AND donateur_id IS NULL
                            )
                            OR
                            (
                                militant_id IS NULL
                                AND donateur_id IS NOT NULL
                            )
                        );


                        CREATE TABLE auth_otp_donateur (

                            id BIGINT NOT NULL AUTO_INCREMENT,

                            reference VARCHAR(36) NOT NULL,

                            telephone VARCHAR(8) NOT NULL,

                            otp_hash VARCHAR(255) NOT NULL,

                            date_creation DATETIME(3) NOT NULL,

                            date_expiration DATETIME(3) NOT NULL,

                            tentatives INT NOT NULL DEFAULT 0,

                            utilise TINYINT(1) NOT NULL DEFAULT 0,

                            PRIMARY KEY (id),

                            CONSTRAINT uk_otp_donateur_reference
                                UNIQUE (reference),

                            INDEX idx_otp_donateur_telephone_date
                                (telephone, date_creation)

                        ) ENGINE=InnoDB
                        DEFAULT CHARSET=utf8mb4
                        COLLATE=utf8mb4_unicode_ci;



