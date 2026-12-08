
-- ==========================================
-- 1. Ajouter le nouveau statut COMPLET
-- ==========================================

ALTER TABLE donateur_externe
    DROP CHECK chk_donateur_statut,
    ADD CONSTRAINT chk_donateur_statut
    CHECK (
        statut_verification IN (
            'INCOMPLET',
            'COMPLET',
            'EN_ATTENTE_VALIDATION',
            'VALIDE',
            'REJETE',
            'SUSPENDU'
        )
    );

-- ==========================================
-- 2. Recalculer les statuts des donateurs
-- ==========================================

UPDATE donateur_externe
SET statut_verification =
    CASE
        WHEN nni IS NOT NULL
            AND nni REGEXP '^[0-9]{10}$'
            AND nom IS NOT NULL
            AND TRIM(nom) <> ''
            AND prenom IS NOT NULL
            AND TRIM(prenom) <> ''
            AND carte_identite_recto IS NOT NULL
            AND TRIM(carte_identite_recto) <> ''
            AND carte_identite_verso IS NOT NULL
            AND TRIM(carte_identite_verso) <> ''
        THEN 'COMPLET'
        ELSE 'INCOMPLET'
    END
WHERE statut_verification IN (
    'INCOMPLET',
    'EN_ATTENTE_VALIDATION',
    'VALIDE'
);
