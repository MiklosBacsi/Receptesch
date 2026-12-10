-- V2: Initial Hungarian categories and tags

INSERT INTO categories (name, slug) VALUES
    ('Leves', 'leves'),
    ('Főétel', 'foetel'),
    ('Desszert', 'desszert'),
    ('Ital', 'ital'),
    ('Előétel', 'eloetel'),
    ('Köret', 'koret'),
    ('Saláta', 'salata'),
    ('Péksütemény', 'peksutemeny'),
    ('Egyéb', 'egyeb');

INSERT INTO tags (name, slug) VALUES
    ('Vegán', 'vegan'),
    ('Vegetáriánus', 'vegetarianus'),
    ('Gluténmentes', 'glutenmentes'),
    ('Laktózmentes', 'laktozmentes'),
    ('Gyors', 'gyors'),
    ('Olcsó', 'olcso'),
    ('Csípős', 'csipos'),
    ('Kolesz-barát', 'kolesz-barat'),
    ('Egészséges', 'egeszseges');
