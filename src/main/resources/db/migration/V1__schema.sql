CREATE TABLE chambres (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    numero_chambre  VARCHAR(20)     NOT NULL,
    type_chambre    VARCHAR(20)     NOT NULL,
    prix_nuit       NUMERIC(10,2)   NOT NULL,
    quantite        INTEGER         NOT NULL,
    version         INTEGER         NOT NULL DEFAULT 0,
    CONSTRAINT ck_chambre_type CHECK (type_chambre IN ('SIMPLE','DOUBLE','SUITE')),
    CONSTRAINT ck_chambre_prix_positif CHECK (prix_nuit > 0),
    CONSTRAINT ck_chambre_quantite_non_negative CHECK (quantite >= 0),
    CONSTRAINT uq_chambre_numero UNIQUE (numero_chambre)
);

CREATE TABLE reservations_hotel (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chambre_id      UUID            NOT NULL REFERENCES chambres(id),
    nom_client      VARCHAR(200)    NOT NULL,
    quantite        INTEGER         NOT NULL,
    date_arrivee    DATE            NOT NULL,
    date_depart     DATE            NOT NULL,
    statut          VARCHAR(20)     NOT NULL DEFAULT 'EN_ATTENTE',
    paiement_id     UUID,
    CONSTRAINT ck_reservation_statut CHECK (statut IN ('EN_ATTENTE','CONFIRMEE','ANNULEE')),
    CONSTRAINT ck_reservation_quantite_positive CHECK (quantite > 0),
    CONSTRAINT ck_reservation_dates CHECK (date_depart > date_arrivee)
);

CREATE INDEX idx_reservation_chambre ON reservations_hotel(chambre_id);
CREATE INDEX idx_reservation_statut  ON reservations_hotel(statut);
CREATE INDEX idx_reservation_client  ON reservations_hotel(nom_client);

CREATE TABLE journal_erreurs (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    date_erreur TIMESTAMP       NOT NULL DEFAULT now(),
    code_http   INTEGER         NOT NULL,
    message     VARCHAR(1000)   NOT NULL
);

CREATE INDEX idx_journal_code ON journal_erreurs(code_http);
CREATE INDEX idx_journal_date ON journal_erreurs(date_erreur);
