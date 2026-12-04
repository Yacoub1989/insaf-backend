DELETE FROM auth_otp_donateur;

ALTER TABLE auth_otp_donateur
    CHANGE COLUMN otp_hash otp VARCHAR(6) NOT NULL;