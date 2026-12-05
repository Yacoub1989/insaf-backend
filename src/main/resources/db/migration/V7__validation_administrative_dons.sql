ALTER TABLE don

    ADD COLUMN statut_validation VARCHAR(30)
        NOT NULL DEFAULT 'EN_ATTENTE_VALIDATION',

    ADD COLUMN valide_par BIGINT DEFAULT NULL,

    ADD COLUMN date_validation DATETIME(3)
        DEFAULT NULL,

    ADD COLUMN motif_rejet VARCHAR(500)
        DEFAULT NULL,

    ADD CONSTRAINT fk_don_validateur
        FOREIGN KEY (valide_par)
        REFERENCES utilisateur(id),

    ADD CONSTRAINT chk_don_statut_validation
        CHECK (
            statut_validation IN (
                'NON_REQUISE',
                'EN_ATTENTE_VALIDATION',
                'VALIDE',
                'REJETE'
            )
        ),

    ADD INDEX idx_don_statut_validation
        (statut_validation, id);


UPDATE don
SET statut_validation = 'NON_REQUISE'
WHERE montant <= 100000;