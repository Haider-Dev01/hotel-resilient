INSERT INTO chambres (numero_chambre, type_chambre, prix_nuit, quantite)
VALUES
    ('101', 'SIMPLE', 80.00, 5),
    ('204', 'DOUBLE', 120.00, 3),
    ('301', 'SUITE', 250.00, 1)
ON CONFLICT (numero_chambre) DO NOTHING;
