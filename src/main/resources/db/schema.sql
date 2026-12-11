-- =====================================================================
-- GameLab · Esquema de la base de datos (MySQL 8)
-- Lo ejecuta automáticamente DatabaseConnection al arrancar la app.
-- Cada sentencia termina en ';' al final de la línea.
-- =====================================================================

CREATE TABLE IF NOT EXISTS usuarios (
  usuario        VARCHAR(20)  NOT NULL PRIMARY KEY,
  nombre         VARCHAR(40)  NOT NULL,
  rol            VARCHAR(10)  NOT NULL DEFAULT 'USER',
  password_hash  VARCHAR(160) NOT NULL,
  creado         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS laptops (
  id            VARCHAR(40)   NOT NULL PRIMARY KEY,
  marca         VARCHAR(30)   NOT NULL,
  modelo        VARCHAR(60)   NOT NULL,
  serie         VARCHAR(30)   NOT NULL,
  precio        INT           NOT NULL,
  cpu           VARCHAR(60)   NOT NULL,
  nucleos       INT           NOT NULL,
  turbo         DECIMAL(3,1)  NOT NULL,
  npu           INT           NOT NULL DEFAULT 0,
  gpu           VARCHAR(60)   NOT NULL,
  vram          INT           NOT NULL,
  tgp           INT           NOT NULL,
  ram           INT           NOT NULL,
  ram_tipo      VARCHAR(20)   NOT NULL,
  ssd           DECIMAL(4,2)  NOT NULL,
  pantalla      DECIMAL(4,1)  NOT NULL,
  resolucion    VARCHAR(40)   NOT NULL,
  panel         VARCHAR(20)   NOT NULL,
  hz            INT           NOT NULL,
  brillo        INT           NOT NULL,
  peso          DECIMAL(4,2)  NOT NULL,
  grosor        DECIMAL(5,2)  NOT NULL,
  bateria       DECIMAL(5,1)  NOT NULL,
  so            VARCHAR(30)   NOT NULL,
  puertos       VARCHAR(120)  NOT NULL,
  refrigeracion VARCHAR(80)   NOT NULL,
  teclado       VARCHAR(60)   NOT NULL,
  color         VARCHAR(30)   NOT NULL,
  chasis        VARCHAR(60)   NOT NULL,
  wifi          VARCHAR(40)   NOT NULL,
  tema_a        CHAR(7)       NOT NULL,
  tema_b        CHAR(7)       NOT NULL,
  destacado     TINYINT(1)    NOT NULL DEFAULT 0,
  lanzamiento   INT           NOT NULL,
  INDEX idx_marca (marca),
  INDEX idx_precio (precio),
  INDEX idx_gpu (gpu)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Migración: en la primera versión `ssd` y `pantalla` eran INT (no admitían 512 GB ni 16,1").
ALTER TABLE laptops MODIFY COLUMN ssd DECIMAL(4,2) NOT NULL;
ALTER TABLE laptops MODIFY COLUMN pantalla DECIMAL(4,1) NOT NULL;

-- Clientes de demostración (contraseñas: gamer123 / patrones, en SHA-256).
-- Roles: ADMIN gestiona todo · VENDEDOR atiende pedidos y consulta stock · USER compra.
-- Las cuentas del personal se crean más abajo, después de las migraciones de DNI.
INSERT IGNORE INTO usuarios (usuario, nombre, rol, password_hash) VALUES
  ('gamer', 'Gamer Pro',     'USER',  '86333ac84810343f726a58b2d531574c6d42d8e88e34035999040d50541d6fe6'),
  ('prof',  'Profesor',      'USER',  'e79dd3580f7d7ba8dfd3966413a32c0a9e78e3be0d9d13efe56d908c65ee7668');

-- Catálogo de laptops (45 modelos)
INSERT IGNORE INTO laptops (id, marca, modelo, serie, precio, cpu, nucleos, turbo, npu, gpu, vram, tgp, ram, ram_tipo, ssd, pantalla, resolucion, panel, hz, brillo, peso, grosor, bateria, so, puertos, refrigeracion, teclado, color, chasis, wifi, tema_a, tema_b, destacado, lanzamiento) VALUES
  ('msi-stealth-16-ai', 'MSI', 'Stealth 16 AI+ B3W', 'Stealth', 2999, 'Intel Core Ultra 9 386H', 16, 4.9, 50, 'NVIDIA GeForce RTX 5080 Laptop', 16, 175, 32, 'LPDDR5X-8533', 2, 16, '2560 × 1600 (QHD+)', 'OLED', 240, 500, 1.99, 16.65, 99.9, 'Windows 11 Pro', '2× Thunderbolt 5, HDMI 2.1, USB-A 3.2, SD Express, 3.5 mm', 'Cooler Boost con Intra Flow (Tri-Path)', 'SteelSeries RGB por tecla', 'Negro carbón', 'Aleación de aluminio', 'Wi-Fi 7 + Bluetooth 5.4', '#c8102e', '#1a1a1a', 1, 2026),
  ('msi-titan-18-hx', 'MSI', 'Titan 18 HX AI', 'Titan', 5499, 'Intel Core Ultra 9 285HX', 24, 5.5, 13, 'NVIDIA GeForce RTX 5090 Laptop', 24, 175, 96, 'DDR5-6400', 4, 18, '3840 × 2400 (UHD+)', 'Mini LED', 120, 1000, 3.6, 32.05, 99.9, 'Windows 11 Pro', '2× Thunderbolt 5, 2× USB-A 3.2, HDMI 2.1, RJ-45 2.5G, 3.5 mm', 'Cooler Boost 5 con cámara de vapor', 'Cherry MX ultra-low profile RGB', 'Negro core', 'Aleación de aluminio y magnesio', 'Wi-Fi 7 + Bluetooth 5.4', '#c8102e', '#1a1a1a', 0, 2025),
  ('msi-raider-18-hx', 'MSI', 'Raider 18 HX AI', 'Raider', 3899, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5080 Laptop', 16, 175, 64, 'DDR5-6400', 2, 18, '2560 × 1600 (WQXGA)', 'IPS', 240, 500, 3.6, 28.6, 99.9, 'Windows 11 Home', '2× Thunderbolt 5, 2× USB-A 3.2, HDMI 2.1, RJ-45 2.5G, 3.5 mm', 'Cooler Boost 5 con cámara de vapor', 'SteelSeries RGB por tecla', 'Negro core', 'Aleación de aluminio', 'Wi-Fi 7 + Bluetooth 5.4', '#c8102e', '#1a1a1a', 0, 2025),
  ('msi-vector-16-hx', 'MSI', 'Vector 16 HX AI', 'Vector', 2299, 'Intel Core Ultra 7 255HX', 20, 5.2, 13, 'NVIDIA GeForce RTX 5070 Ti Laptop', 12, 140, 32, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 240, 500, 2.7, 24.9, 90, 'Windows 11 Home', '2× Thunderbolt 5, 2× USB-A 3.2, HDMI 2.1, RJ-45 2.5G, 3.5 mm', 'Cooler Boost 5 con cámara de vapor', 'SteelSeries RGB por tecla', 'Negro core', 'Aleación de aluminio', 'Wi-Fi 7 + Bluetooth 5.4', '#c8102e', '#1a1a1a', 0, 2025),
  ('msi-sword-16-hx', 'MSI', 'Sword 16 HX', 'Sword', 1599, 'Intel Core i7-14650HX', 16, 5.2, 0, 'NVIDIA GeForce RTX 5070 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '1920 × 1200 (WUXGA)', 'IPS', 144, 300, 2.3, 24.2, 65, 'Windows 11 Home', '2× Thunderbolt 5, 2× USB-A 3.2, HDMI 2.1, RJ-45 2.5G, 3.5 mm', 'Cooler Boost 5 con cámara de vapor', 'Retroiluminado azul', 'Gris cosmos', 'Plástico reforzado', 'Wi-Fi 7 + Bluetooth 5.4', '#c8102e', '#1a1a1a', 0, 2025),
  ('msi-katana-15-hx', 'MSI', 'Katana 15 HX B14V', 'Katana', 1299, 'Intel Core i7-14650HX', 16, 5.2, 0, 'NVIDIA GeForce RTX 5060 Laptop', 8, 115, 16, 'DDR5-5600', 1, 15.6, '1920 × 1080 (FHD)', 'IPS', 144, 300, 2.25, 24.9, 53.5, 'Windows 11 Home', '2× Thunderbolt 5, 2× USB-A 3.2, HDMI 2.1, RJ-45 2.5G, 3.5 mm', 'Cooler Boost 5 con cámara de vapor', 'Retroiluminado rojo', 'Negro', 'Plástico reforzado', 'Wi-Fi 7 + Bluetooth 5.4', '#c8102e', '#1a1a1a', 0, 2025),
  ('msi-bravo-15', 'MSI', 'Bravo 15 C7V', 'Bravo', 949, 'AMD Ryzen 5 7535HS', 6, 4.6, 0, 'NVIDIA GeForce RTX 4050 Laptop', 6, 75, 16, 'DDR5-4800', 0.5, 15.6, '1920 × 1080 (FHD)', 'IPS', 144, 250, 1.86, 21.7, 53.5, 'Windows 11 Home', 'USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Cooler Boost 5 con 2 ventiladores', 'Retroiluminado blanco', 'Gris', 'Aluminio y plástico', 'Wi-Fi 6E + Bluetooth 5.3', '#c8102e', '#1a1a1a', 0, 2024),
  ('asus-rog-zephyrus-g16', 'ASUS', 'ROG Zephyrus G16 (2025)', 'Zephyrus', 2799, 'Intel Core Ultra 9 285H', 16, 5.4, 13, 'NVIDIA GeForce RTX 5080 Laptop', 16, 120, 32, 'LPDDR5X-7467', 2, 16, '2560 × 1600 (QHD+)', 'OLED', 240, 500, 1.95, 16.4, 90, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Cámara de vapor + metal líquido', 'RGB single-zone', 'Eclipse Gray', 'Aluminio CNC', 'Wi-Fi 7 + Bluetooth 5.4', '#ff4d4d', '#0f0f10', 1, 2025),
  ('asus-rog-zephyrus-g14', 'ASUS', 'ROG Zephyrus G14 (2025)', 'Zephyrus', 2199, 'AMD Ryzen AI 9 365', 10, 5.0, 50, 'NVIDIA GeForce RTX 5070 Laptop', 8, 90, 32, 'LPDDR5X-6400', 1, 14, '2880 × 1800 (QHD+)', 'OLED', 120, 500, 1.5, 15.9, 73, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Cámara de vapor + metal líquido', 'RGB single-zone', 'Platinum White', 'Aluminio CNC', 'Wi-Fi 7 + Bluetooth 5.4', '#ff4d4d', '#0f0f10', 1, 2025),
  ('asus-rog-strix-scar-18', 'ASUS', 'ROG Strix SCAR 18 (2025)', 'Strix', 4299, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5090 Laptop', 24, 175, 64, 'DDR5-5600', 4, 18, '2560 × 1600 (WQXGA)', 'Mini LED', 240, 1200, 3.1, 30.8, 90, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Arc Flow con metal líquido', 'RGB por tecla Aura Sync', 'Off Black', 'Aluminio CNC', 'Wi-Fi 7 + Bluetooth 5.4', '#ff4d4d', '#0f0f10', 1, 2025),
  ('asus-rog-strix-g16', 'ASUS', 'ROG Strix G16 (2025)', 'Strix', 1999, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5070 Ti Laptop', 12, 140, 32, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 240, 500, 2.5, 23.9, 90, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Arc Flow con metal líquido', 'RGB por tecla Aura Sync', 'Eclipse Gray', 'Aluminio CNC', 'Wi-Fi 7 + Bluetooth 5.4', '#ff4d4d', '#0f0f10', 0, 2025),
  ('asus-rog-zephyrus-g16-2024', 'ASUS', 'ROG Zephyrus G16 (2024)', 'Zephyrus', 1699, 'Intel Core Ultra 9 185H', 16, 5.1, 11, 'NVIDIA GeForce RTX 4070 Laptop', 8, 90, 16, 'LPDDR5X-7467', 1, 16, '2560 × 1600 (QHD+)', 'OLED', 240, 500, 1.95, 16.4, 90, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Cámara de vapor + metal líquido', 'RGB single-zone', 'Eclipse Gray', 'Aluminio CNC', 'Wi-Fi 6E + Bluetooth 5.3', '#ff4d4d', '#0f0f10', 0, 2024),
  ('asus-tuf-f16', 'ASUS', 'TUF Gaming F16 (2025)', 'TUF', 1499, 'Intel Core Ultra 7 255HX', 20, 5.2, 13, 'NVIDIA GeForce RTX 5060 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '1920 × 1200 (WUXGA)', 'IPS', 165, 400, 2.2, 21.9, 90, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Arc Flow con 3 ventiladores', 'RGB single-zone', 'Mecha Gray', 'Aluminio y plástico (MIL-STD-810H)', 'Wi-Fi 6E + Bluetooth 5.3', '#ff4d4d', '#0f0f10', 0, 2025),
  ('asus-tuf-a16', 'ASUS', 'TUF Gaming A16 (2025)', 'TUF', 1599, 'AMD Ryzen 9 8940HX', 16, 5.3, 0, 'NVIDIA GeForce RTX 5070 Ti Laptop', 12, 140, 16, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 165, 400, 2.2, 22.9, 90, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Arc Flow con 3 ventiladores', 'RGB single-zone', 'Jaeger Gray', 'Aluminio y plástico (MIL-STD-810H)', 'Wi-Fi 6E + Bluetooth 5.3', '#ffb800', '#141210', 0, 2025),
  ('asus-tuf-a15', 'ASUS', 'TUF Gaming A15 (2024)', 'TUF', 1099, 'AMD Ryzen 7 7435HS', 8, 4.5, 0, 'NVIDIA GeForce RTX 4060 Laptop', 8, 140, 16, 'DDR5-4800', 1, 15.6, '1920 × 1080 (FHD)', 'IPS', 144, 250, 2.2, 24.9, 90, 'Windows 11 Home', 'Thunderbolt 4, USB-C 3.2, 2× USB-A, HDMI 2.1, SD Express, 3.5 mm', 'Arc Flow con 2 ventiladores', 'RGB single-zone', 'Mecha Gray', 'Plástico (MIL-STD-810H)', 'Wi-Fi 6 + Bluetooth 5.2', '#ffb800', '#141210', 0, 2024),
  ('lenovo-legion-pro-7i', 'Lenovo', 'Legion Pro 7i Gen 10', 'Legion', 2699, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5080 Laptop', 16, 175, 32, 'DDR5-6400', 1, 16, '2560 × 1600 (WQXGA)', 'OLED', 240, 500, 2.72, 21.9, 99, 'Windows 11 Home', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Legion Coldfront Vapor', 'Legion TrueStrike RGB por tecla', 'Eclipse Black', 'Aluminio y magnesio', 'Wi-Fi 7 + Bluetooth 5.4', '#3d7bff', '#0c1220', 0, 2025),
  ('lenovo-legion-9i', 'Lenovo', 'Legion 9i Gen 10', 'Legion', 4999, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5090 Laptop', 24, 175, 64, 'DDR5-6400', 2, 16, '3200 × 2000 (3.2K)', 'Mini LED', 165, 1200, 2.56, 22.7, 99.9, 'Windows 11 Pro', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Legion Coldfront con refrigeración líquida', 'Legion TrueStrike RGB por tecla', 'Carbon Black', 'Fibra de carbono forjada', 'Wi-Fi 7 + Bluetooth 5.4', '#3d7bff', '#0c1220', 1, 2025),
  ('lenovo-legion-pro-5i', 'Lenovo', 'Legion Pro 5i Gen 10', 'Legion', 1899, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5070 Ti Laptop', 12, 140, 32, 'DDR5-6400', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 240, 500, 2.72, 25.9, 80, 'Windows 11 Home', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Legion Coldfront Vapor', 'Legion TrueStrike RGB por tecla', 'Eclipse Black', 'Aluminio y magnesio', 'Wi-Fi 7 + Bluetooth 5.4', '#3d7bff', '#0c1220', 0, 2025),
  ('lenovo-legion-slim-5', 'Lenovo', 'Legion Slim 5 16 (2025)', 'Legion', 1499, 'AMD Ryzen 7 8845HS', 8, 5.1, 16, 'NVIDIA GeForce RTX 5060 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 165, 350, 2.3, 21.9, 80, 'Windows 11 Home', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Legion Coldfront Vapor', 'Legion TrueStrike RGB por tecla', 'Glacier White', 'Aluminio y magnesio', 'Wi-Fi 6E + Bluetooth 5.3', '#3d7bff', '#0c1220', 0, 2025),
  ('lenovo-loq-15', 'Lenovo', 'LOQ 15 (2025)', 'LOQ', 1199, 'Intel Core i7-14650HX', 16, 5.2, 0, 'NVIDIA GeForce RTX 5060 Laptop', 8, 115, 16, 'DDR5-5600', 1, 15.6, '1920 × 1080 (FHD)', 'IPS', 144, 300, 2.4, 24.9, 60, 'Windows 11 Home', 'USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Doble ventilador con 4 salidas', 'Retroiluminado blanco', 'Luna Grey', 'Plástico reforzado', 'Wi-Fi 6 + Bluetooth 5.2', '#60a5fa', '#0b1220', 0, 2025),
  ('lenovo-loq-16', 'Lenovo', 'LOQ 16 (2024)', 'LOQ', 1199, 'Intel Core i5-13450HX', 10, 4.6, 0, 'NVIDIA GeForce RTX 4060 Laptop', 8, 115, 16, 'DDR5-5200', 1, 16, '1920 × 1200 (WUXGA)', 'IPS', 165, 350, 2.4, 25.2, 60, 'Windows 11 Home', 'USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Doble ventilador con 4 salidas', 'Retroiluminado blanco', 'Luna Grey', 'Plástico reforzado', 'Wi-Fi 6 + Bluetooth 5.2', '#60a5fa', '#0b1220', 0, 2024),
  ('razer-blade-16', 'Razer', 'Blade 16 (2025)', 'Blade', 3499, 'AMD Ryzen AI 9 HX 370', 12, 5.1, 50, 'NVIDIA GeForce RTX 5090 Laptop', 24, 160, 32, 'LPDDR5X-8000', 2, 16, '2560 × 1600 (QHD+)', 'OLED', 240, 400, 2.14, 17.4, 90, 'Windows 11 Home', '2× USB4, 3× USB-A, HDMI 2.1, SD UHS-II, 3.5 mm', 'Cámara de vapor con ventiladores de 66 aspas', 'Razer Chroma RGB por tecla', 'Negro', 'Aluminio CNC unibody', 'Wi-Fi 7 + Bluetooth 5.4', '#44d62c', '#050a05', 1, 2025),
  ('razer-blade-18', 'Razer', 'Blade 18 (2025)', 'Blade', 4499, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5090 Laptop', 24, 175, 64, 'DDR5-6400', 2, 18, '3840 × 2400 (UHD+)', 'Mini LED', 240, 1000, 3.1, 21.9, 99.9, 'Windows 11 Home', '2× USB4, 3× USB-A, HDMI 2.1, SD UHS-II, 3.5 mm', 'Cámara de vapor con ventiladores de 66 aspas', 'Razer Chroma RGB por tecla', 'Negro', 'Aluminio CNC unibody', 'Wi-Fi 7 + Bluetooth 5.4', '#44d62c', '#050a05', 0, 2025),
  ('razer-blade-14', 'Razer', 'Blade 14 (2025)', 'Blade', 2399, 'AMD Ryzen AI 9 365', 10, 5.0, 50, 'NVIDIA GeForce RTX 5070 Laptop', 8, 100, 32, 'LPDDR5X-8000', 1, 14, '2880 × 1800 (QHD+)', 'OLED', 120, 500, 1.63, 15.9, 72, 'Windows 11 Home', '2× USB4, 3× USB-A, HDMI 2.1, SD UHS-II, 3.5 mm', 'Cámara de vapor con ventiladores de 66 aspas', 'Razer Chroma RGB por tecla', 'Mercury White', 'Aluminio CNC unibody', 'Wi-Fi 7 + Bluetooth 5.4', '#44d62c', '#050a05', 0, 2025),
  ('acer-predator-helios-18', 'Acer', 'Predator Helios 18 AI', 'Predator', 3299, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5090 Laptop', 24, 175, 64, 'DDR5-6400', 2, 18, '3840 × 2400 (WQUXGA)', 'Mini LED', 250, 1000, 3.3, 28.8, 99, 'Windows 11 Home', '2× Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, microSD, 3.5 mm', 'AeroBlade 3D 6ª gen + metal líquido', 'Mecánico MagKey 4.0 RGB', 'Abyssal Black', 'Aluminio', 'Wi-Fi 7 + Bluetooth 5.4', '#00c2ff', '#04101c', 0, 2025),
  ('acer-predator-helios-16', 'Acer', 'Predator Helios 16 AI', 'Predator', 2699, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5080 Laptop', 16, 175, 32, 'DDR5-6400', 1, 16, '2560 × 1600 (WQXGA)', 'OLED', 240, 500, 2.7, 26.5, 99, 'Windows 11 Home', 'Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, microSD, 3.5 mm', 'AeroBlade 3D 6ª gen + metal líquido', 'Mecánico MagKey 4.0 RGB', 'Abyssal Black', 'Aluminio', 'Wi-Fi 7 + Bluetooth 5.4', '#00c2ff', '#04101c', 0, 2025),
  ('acer-predator-triton-14x', 'Acer', 'Predator Triton 14X', 'Triton', 2399, 'Intel Core Ultra 9 285H', 16, 5.4, 13, 'NVIDIA GeForce RTX 5070 Ti Laptop', 12, 115, 32, 'LPDDR5X-8533', 1, 14.5, '2880 × 1800 (3K)', 'Mini LED', 120, 1000, 1.8, 19.9, 76, 'Windows 11 Home', 'Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, microSD, 3.5 mm', 'AeroBlade 3D 6ª gen + metal líquido', 'RGB por tecla', 'Sparkly Silver', 'Aleación de magnesio', 'Wi-Fi 7 + Bluetooth 5.4', '#00c2ff', '#04101c', 1, 2025),
  ('acer-predator-helios-neo-16', 'Acer', 'Predator Helios Neo 16 (2025)', 'Predator', 1899, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5070 Laptop', 8, 140, 16, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 180, 500, 2.8, 27.9, 76, 'Windows 11 Home', 'Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, microSD, 3.5 mm', 'AeroBlade 3D con 2 ventiladores', 'RGB por tecla', 'Abyssal Black', 'Aluminio y plástico', 'Wi-Fi 7 + Bluetooth 5.4', '#00c2ff', '#04101c', 0, 2025),
  ('acer-nitro-v16', 'Acer', 'Nitro V 16 AI', 'Nitro', 1399, 'AMD Ryzen AI 7 350', 8, 5.0, 50, 'NVIDIA GeForce RTX 5070 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '1920 × 1200 (WUXGA)', 'IPS', 180, 400, 2.3, 23.6, 76, 'Windows 11 Home', '2× USB-C (1 DP), 2× USB-A, HDMI 2.1, RJ-45, microSD, 3.5 mm', 'Doble ventilador + 4 tubos de calor', 'RGB 4 zonas', 'Obsidian Black', 'Plástico con tapa de aluminio', 'Wi-Fi 6E + Bluetooth 5.3', '#00c2ff', '#04101c', 0, 2025),
  ('acer-nitro-17', 'Acer', 'Nitro 17 (2025)', 'Nitro', 1699, 'AMD Ryzen 9 8940HX', 16, 5.3, 0, 'NVIDIA GeForce RTX 5070 Laptop', 8, 115, 16, 'DDR5-5600', 1, 17.3, '2560 × 1440 (QHD)', 'IPS', 180, 400, 3.0, 27.9, 90, 'Windows 11 Home', '2× USB-C (1 DP), 2× USB-A, HDMI 2.1, RJ-45, microSD, 3.5 mm', 'Doble ventilador + 4 tubos de calor', 'RGB 4 zonas', 'Obsidian Black', 'Plástico con tapa de aluminio', 'Wi-Fi 6E + Bluetooth 5.3', '#00c2ff', '#04101c', 0, 2025),
  ('hp-omen-max-16', 'HP', 'OMEN MAX 16', 'OMEN', 2499, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5080 Laptop', 16, 175, 32, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'OLED', 240, 500, 2.7, 23.9, 83, 'Windows 11 Home', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'OMEN Tempest Cooling + cámara de vapor', 'RGB por tecla', 'Shadow Black', 'Aluminio y policarbonato', 'Wi-Fi 7 + Bluetooth 5.4', '#c084fc', '#100a18', 0, 2025),
  ('hp-omen-17', 'HP', 'OMEN 17 (2025)', 'OMEN', 2399, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5070 Ti Laptop', 12, 150, 32, 'DDR5-5600', 1, 17.3, '2560 × 1440 (QHD)', 'IPS', 240, 500, 2.9, 25.9, 83, 'Windows 11 Home', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'OMEN Tempest Cooling + cámara de vapor', 'RGB por tecla', 'Shadow Black', 'Aluminio y policarbonato', 'Wi-Fi 7 + Bluetooth 5.4', '#c084fc', '#100a18', 0, 2025),
  ('hp-omen-transcend-14', 'HP', 'OMEN Transcend 14 (2025)', 'OMEN', 1999, 'Intel Core Ultra 7 265H', 16, 5.3, 13, 'NVIDIA GeForce RTX 5070 Laptop', 8, 90, 32, 'LPDDR5X-7467', 1, 14, '2880 × 1800 (2.8K)', 'OLED', 120, 500, 1.63, 17.9, 71, 'Windows 11 Home', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'OMEN Tempest Cooling + cámara de vapor', 'RGB por tecla', 'Ceramic White', 'Aleación de magnesio', 'Wi-Fi 7 + Bluetooth 5.4', '#c084fc', '#100a18', 1, 2025),
  ('hp-omen-16-slim', 'HP', 'OMEN 16 Slim (2025)', 'OMEN', 1799, 'Intel Core Ultra 7 255HX', 20, 5.2, 13, 'NVIDIA GeForce RTX 5070 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 240, 500, 2.1, 19.9, 83, 'Windows 11 Home', '2× Thunderbolt 4, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'OMEN Tempest Cooling + cámara de vapor', 'RGB por tecla', 'Shadow Black', 'Aluminio y policarbonato', 'Wi-Fi 7 + Bluetooth 5.4', '#c084fc', '#100a18', 0, 2025),
  ('hp-victus-16', 'HP', 'Victus 16 (2025)', 'Victus', 1099, 'AMD Ryzen 7 8845HS', 8, 5.1, 16, 'NVIDIA GeForce RTX 5060 Laptop', 8, 100, 16, 'DDR5-5600', 1, 16.1, '1920 × 1080 (FHD)', 'IPS', 144, 300, 2.3, 23.5, 70, 'Windows 11 Home', 'USB-C 3.2, 2× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Doble ventilador OMEN Tempest', 'Retroiluminado blanco', 'Performance Blue', 'Plástico reforzado', 'Wi-Fi 6E + Bluetooth 5.3', '#c084fc', '#100a18', 0, 2025),
  ('hp-victus-15', 'HP', 'Victus 15 (2024)', 'Victus', 849, 'Intel Core i5-13450HX', 10, 4.6, 0, 'NVIDIA GeForce RTX 4050 Laptop', 6, 90, 16, 'DDR5-4800', 0.5, 15.6, '1920 × 1080 (FHD)', 'IPS', 144, 250, 2.29, 23.5, 52.5, 'Windows 11 Home', 'USB-C 3.2, 2× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'Doble ventilador OMEN Tempest', 'Retroiluminado blanco', 'Mica Silver', 'Plástico reforzado', 'Wi-Fi 6 + Bluetooth 5.3', '#c084fc', '#100a18', 0, 2024),
  ('alienware-16-aurora', 'Alienware', '16 Area-51', 'Area-51', 3199, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5080 Laptop', 16, 175, 32, 'DDR5-6400', 2, 16, '2560 × 1600 (QHD+)', 'IPS', 240, 500, 3.4, 28.5, 96, 'Windows 11 Home', '2× Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, SD, 3.5 mm', 'Cryo-tech con doble ventilador y cámara de vapor', 'AlienFX RGB por tecla', 'Liquid Teal', 'Aluminio anodizado', 'Wi-Fi 7 + Bluetooth 5.4', '#2dd4bf', '#06131a', 0, 2025),
  ('alienware-18-area51', 'Alienware', '18 Area-51', 'Area-51', 4599, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5090 Laptop', 24, 175, 64, 'DDR5-6400', 2, 18, '2560 × 1600 (WQXGA)', 'IPS', 300, 500, 4.3, 31.0, 96, 'Windows 11 Home', '2× Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, SD, 3.5 mm', 'Cryo-tech con doble ventilador y cámara de vapor', 'AlienFX RGB por tecla', 'Liquid Teal', 'Aluminio anodizado', 'Wi-Fi 7 + Bluetooth 5.4', '#2dd4bf', '#06131a', 0, 2025),
  ('alienware-16x-aurora', 'Alienware', '16X Aurora', 'Aurora', 1999, 'Intel Core Ultra 7 255HX', 20, 5.2, 13, 'NVIDIA GeForce RTX 5070 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '2560 × 1600 (WQXGA)', 'IPS', 240, 500, 2.7, 24.9, 80, 'Windows 11 Home', '2× Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, SD, 3.5 mm', 'Cryo-tech con doble ventilador y cámara de vapor', 'AlienFX RGB por tecla', 'Interstellar Indigo', 'Aluminio anodizado', 'Wi-Fi 7 + Bluetooth 5.4', '#2dd4bf', '#06131a', 0, 2025),
  ('alienware-m16-r2', 'Alienware', 'm16 R2 (2024)', 'm16', 1799, 'Intel Core Ultra 7 155H', 16, 4.8, 11, 'NVIDIA GeForce RTX 4070 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '2560 × 1600 (QHD+)', 'IPS', 240, 500, 2.2, 22.6, 90, 'Windows 11 Home', '2× Thunderbolt 5, 3× USB-A, HDMI 2.1, RJ-45 2.5G, SD, 3.5 mm', 'Cryo-tech con doble ventilador y cámara de vapor', 'AlienFX RGB por tecla', 'Dark Metallic Moon', 'Aluminio anodizado', 'Wi-Fi 6E + Bluetooth 5.3', '#2dd4bf', '#06131a', 0, 2024),
  ('gigabyte-aorus-16x', 'Gigabyte', 'AORUS Master 16', 'AORUS', 2899, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5080 Laptop', 16, 175, 32, 'DDR5-5600', 2, 16, '2560 × 1600 (WQXGA)', 'OLED', 240, 500, 2.5, 23.5, 99, 'Windows 11 Home', 'Thunderbolt 5, USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45 2.5G, 3.5 mm', 'WINDFORCE Infinity EX', 'RGB por tecla', 'Negro', 'Aluminio', 'Wi-Fi 7 + Bluetooth 5.4', '#ff7a00', '#160e05', 0, 2025),
  ('gigabyte-aorus-master-18', 'Gigabyte', 'AORUS Master 18', 'AORUS', 3799, 'Intel Core Ultra 9 275HX', 24, 5.4, 13, 'NVIDIA GeForce RTX 5090 Laptop', 24, 175, 64, 'DDR5-5600', 2, 18, '2560 × 1600 (WQXGA)', 'Mini LED', 240, 1000, 3.2, 28.9, 99, 'Windows 11 Home', 'Thunderbolt 5, USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45 2.5G, 3.5 mm', 'WINDFORCE Infinity EX', 'RGB por tecla', 'Negro', 'Aluminio', 'Wi-Fi 7 + Bluetooth 5.4', '#ff7a00', '#160e05', 0, 2025),
  ('gigabyte-g6x', 'Gigabyte', 'G6X (2025)', 'G', 1399, 'Intel Core i7-13650HX', 14, 4.9, 0, 'NVIDIA GeForce RTX 5060 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '1920 × 1200 (WUXGA)', 'IPS', 165, 300, 2.5, 27.0, 73, 'Windows 11 Home', 'USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'WINDFORCE con 2 ventiladores', 'Retroiluminado RGB 1 zona', 'Negro', 'Plástico reforzado', 'Wi-Fi 6E + Bluetooth 5.3', '#ff7a00', '#160e05', 0, 2025),
  ('gigabyte-g5', 'Gigabyte', 'G5 KF (2024)', 'G', 899, 'Intel Core i5-12500H', 12, 4.5, 0, 'NVIDIA GeForce RTX 4060 Laptop', 8, 105, 16, 'DDR5-4800', 0.5, 15.6, '1920 × 1080 (FHD)', 'IPS', 144, 250, 2.2, 24.4, 54, 'Windows 11 Home', 'USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45, 3.5 mm', 'WINDFORCE con 2 ventiladores', 'Retroiluminado RGB 1 zona', 'Negro', 'Plástico reforzado', 'Wi-Fi 6 + Bluetooth 5.2', '#ff7a00', '#160e05', 0, 2024),
  ('dell-g16', 'Dell', 'G16 (2025)', 'G', 1399, 'Intel Core i7-14650HX', 16, 5.2, 0, 'NVIDIA GeForce RTX 5060 Laptop', 8, 115, 16, 'DDR5-5600', 1, 16, '2560 × 1600 (QHD+)', 'IPS', 240, 400, 2.75, 26.9, 86, 'Windows 11 Home', 'USB-C 3.2, 3× USB-A, HDMI 2.1, RJ-45, SD, 3.5 mm', 'Doble ventilador con 4 salidas', 'Retroiluminado RGB 4 zonas', 'Metallic Nightshade', 'Aluminio y plástico', 'Wi-Fi 6E + Bluetooth 5.3', '#60a5fa', '#0b1220', 0, 2025);

-- Perfil compartido de la empresa (una única ficha).
CREATE TABLE IF NOT EXISTS empresa (
  id TINYINT PRIMARY KEY,
  nombre VARCHAR(100) NOT NULL,
  razon VARCHAR(150) NOT NULL,
  ruc VARCHAR(11) NOT NULL,
  actividad VARCHAR(100) NOT NULL,
  descripcion VARCHAR(800) NOT NULL,
  publico VARCHAR(100) NOT NULL,
  modalidad VARCHAR(100) NOT NULL,
  mision VARCHAR(500) NOT NULL,
  vision VARCHAR(500) NOT NULL,
  correo VARCHAR(150) NOT NULL,
  telefono VARCHAR(20) NOT NULL,
  ciudad VARCHAR(100) NOT NULL,
  direccion VARCHAR(200) NOT NULL,
  servicios VARCHAR(200) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Clientes comerciales: no concede cuentas ni permisos de acceso.
CREATE TABLE IF NOT EXISTS clientes (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  dni CHAR(8) NOT NULL UNIQUE,
  nombres VARCHAR(80) NOT NULL,
  apellidos VARCHAR(100) NOT NULL,
  correo VARCHAR(150) NOT NULL,
  telefono VARCHAR(20) NOT NULL,
  direccion VARCHAR(200) NOT NULL,
  creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS preferencias_clientes (
  usuario VARCHAR(20) NOT NULL PRIMARY KEY,
  correo VARCHAR(150) NOT NULL DEFAULT '',
  telefono VARCHAR(9) NOT NULL DEFAULT '',
  por_correo BOOLEAN NOT NULL DEFAULT FALSE,
  por_telefono BOOLEAN NOT NULL DEFAULT FALSE,
  canal_telefono VARCHAR(10) NOT NULL DEFAULT 'sms',
  novedades BOOLEAN NOT NULL DEFAULT FALSE,
  ofertas BOOLEAN NOT NULL DEFAULT FALSE,
  actualizado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (usuario) REFERENCES usuarios(usuario) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS notificaciones_salida (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  usuario VARCHAR(20) NOT NULL,
  laptop_id VARCHAR(40) NOT NULL,
  tipo VARCHAR(12) NOT NULL,
  canal VARCHAR(10) NOT NULL,
  estado VARCHAR(24) NOT NULL DEFAULT 'PENDIENTE',
  detalle VARCHAR(120) NOT NULL DEFAULT '',
  creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_envio_estado (estado),
  FOREIGN KEY (usuario) REFERENCES usuarios(usuario) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Vinculación explícita: un cliente por cuenta, sin apropiarse de fichas por DNI.
CREATE TABLE IF NOT EXISTS cliente_cuentas (
  usuario VARCHAR(20) NOT NULL PRIMARY KEY,
  cliente_id BIGINT NOT NULL UNIQUE,
  FOREIGN KEY (usuario) REFERENCES usuarios(usuario) ON DELETE CASCADE,
  FOREIGN KEY (cliente_id) REFERENCES clientes(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Aceptación explícita del formulario de cliente, registrada con fecha del servidor.
CREATE TABLE IF NOT EXISTS aceptaciones_terminos (
  usuario VARCHAR(20) NOT NULL,
  version VARCHAR(20) NOT NULL,
  aceptado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (usuario, version)
);

CREATE TABLE IF NOT EXISTS ubicaciones_clientes (
 cliente_id BIGINT NOT NULL PRIMARY KEY,
 latitud DECIMAL(9,6) NOT NULL,
 longitud DECIMAL(9,6) NOT NULL,
 FOREIGN KEY (cliente_id) REFERENCES clientes(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Empresas asociadas independientes. Se conserva la antigua tabla empresa.
CREATE TABLE IF NOT EXISTS empresas_asociadas (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  nombre VARCHAR(100) NOT NULL,
  razon VARCHAR(150) NOT NULL,
  ruc VARCHAR(11) NOT NULL UNIQUE,
  actividad VARCHAR(100) NOT NULL,
  descripcion VARCHAR(800) NOT NULL,
  publico VARCHAR(100) NOT NULL,
  modalidad VARCHAR(100) NOT NULL,
  mision VARCHAR(500) NOT NULL,
  vision VARCHAR(500) NOT NULL,
  correo VARCHAR(150) NOT NULL,
  telefono VARCHAR(20) NOT NULL,
  ciudad VARCHAR(100) NOT NULL,
  direccion VARCHAR(200) NOT NULL,
  servicios VARCHAR(200) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Tienda: stock independiente del catálogo y pedidos con precios históricos.
CREATE TABLE IF NOT EXISTS tienda_stock (
 laptop_id VARCHAR(40) PRIMARY KEY,
 unidades INT NOT NULL DEFAULT 0,
 FOREIGN KEY (laptop_id) REFERENCES laptops(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS tienda_carrito (
 usuario VARCHAR(20) NOT NULL,
 laptop_id VARCHAR(40) NOT NULL,
 cantidad INT NOT NULL,
 PRIMARY KEY(usuario,laptop_id),
 FOREIGN KEY(usuario) REFERENCES usuarios(usuario),
 FOREIGN KEY(laptop_id) REFERENCES laptops(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS tienda_pedidos (
 id VARCHAR(36) PRIMARY KEY,
 usuario VARCHAR(20) NOT NULL,
 clave VARCHAR(36) NOT NULL,
 creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 estado VARCHAR(24) NOT NULL DEFAULT 'PENDIENTE',
 pago VARCHAR(24) NOT NULL DEFAULT 'PENDIENTE',
 metodo VARCHAR(24) NOT NULL,
 moneda CHAR(3) NOT NULL DEFAULT 'USD',
 subtotal DECIMAL(12,2) NOT NULL,
 envio DECIMAL(12,2) NOT NULL,
 total DECIMAL(12,2) NOT NULL,
 nombre VARCHAR(100) NOT NULL,
 correo VARCHAR(150) NOT NULL,
 telefono CHAR(9) NOT NULL,
 direccion VARCHAR(250) NOT NULL,
 ciudad VARCHAR(80) NOT NULL,
 entrega VARCHAR(20) NOT NULL,
 transportista VARCHAR(80) NOT NULL DEFAULT '',
 seguimiento VARCHAR(100) NOT NULL DEFAULT '',
 UNIQUE KEY usuario_clave(usuario,clave),
 FOREIGN KEY(usuario) REFERENCES usuarios(usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- Resumen del método de pago (sin número completo, CVV ni códigos). Se añade solo si falta.
SET @sql_metodo_detalle = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tienda_pedidos ADD COLUMN metodo_detalle VARCHAR(80) NOT NULL DEFAULT "" AFTER metodo', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tienda_pedidos' AND COLUMN_NAME = 'metodo_detalle');
PREPARE agregar_metodo_detalle FROM @sql_metodo_detalle;
EXECUTE agregar_metodo_detalle;
DEALLOCATE PREPARE agregar_metodo_detalle;
CREATE TABLE IF NOT EXISTS tienda_lineas (
 pedido_id VARCHAR(36) NOT NULL,
 laptop_id VARCHAR(40) NOT NULL,
 modelo VARCHAR(100) NOT NULL,
 cantidad INT NOT NULL,
 precio DECIMAL(12,2) NOT NULL,
 PRIMARY KEY(pedido_id,laptop_id),
 FOREIGN KEY(pedido_id) REFERENCES tienda_pedidos(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS tienda_eventos (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 pedido_id VARCHAR(36) NOT NULL,
 creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 mensaje VARCHAR(250) NOT NULL,
 FOREIGN KEY(pedido_id) REFERENCES tienda_pedidos(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- Observer: qué observadores están suscritos, stock mínimo y avisos recibidos.
CREATE TABLE IF NOT EXISTS tienda_alertas_config (
 id TINYINT PRIMARY KEY,
 minimo INT NOT NULL,
 compras BOOLEAN NOT NULL,
 panel BOOLEAN NOT NULL,
 auditoria BOOLEAN NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO tienda_alertas_config(id,minimo,compras,panel,auditoria) VALUES(1,2,TRUE,TRUE,TRUE);
CREATE TABLE IF NOT EXISTS tienda_alertas (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 destino VARCHAR(12) NOT NULL,
 laptop_id VARCHAR(40) NOT NULL,
 modelo VARCHAR(100) NOT NULL,
 stock INT NOT NULL,
 mensaje VARCHAR(250) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- Existencias simuladas exclusivamente para la tienda en modo PRUEBA.
-- INSERT IGNORE preserva cantidades ya modificadas y nunca repone ventas.
INSERT IGNORE INTO tienda_stock(laptop_id,unidades) SELECT id,5 FROM laptops;

-- Cada vez que un cliente añade una laptop al comparador (gráfico "más comparadas" del panel).
CREATE TABLE IF NOT EXISTS comparaciones (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 usuario VARCHAR(20) NOT NULL,
 laptop_id VARCHAR(40) NOT NULL,
 creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_comparaciones_laptop (laptop_id),
 FOREIGN KEY (laptop_id) REFERENCES laptops(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Bloqueo de cuenta tras 4 contraseñas incorrectas seguidas. Sin clave foránea a propósito:
-- un usuario inexistente se bloquea igual, así no se revela qué cuentas existen.
-- Del código de desbloqueo solo se guarda su hash, nunca el número.
CREATE TABLE IF NOT EXISTS bloqueos_cuenta (
  usuario VARCHAR(20) NOT NULL PRIMARY KEY,
  fallos INT NOT NULL DEFAULT 0,
  ultimo_fallo TIMESTAMP NULL,
  bloqueada BOOLEAN NOT NULL DEFAULT FALSE,
  codigo_hash CHAR(64) NULL,
  codigo_expira TIMESTAMP NULL,
  intentos_codigo INT NOT NULL DEFAULT 0,
  ultimo_envio TIMESTAMP NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Correo de la cuenta, pedido al registrarse: ahí llega el código de desbloqueo. Se añade solo si falta.
SET @sql_correo_usuario = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE usuarios ADD COLUMN correo VARCHAR(150) NOT NULL DEFAULT "" AFTER nombre', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'correo');
PREPARE agregar_correo_usuario FROM @sql_correo_usuario;
EXECUTE agregar_correo_usuario;
DEALLOCATE PREPARE agregar_correo_usuario;

-- ============================================================
-- 2026-11-10 · Login con DNI, verificación de identidad, ventas de mostrador
-- Todas las migraciones comprueban antes si la columna o el índice ya existen,
-- así el script se puede ejecutar sobre una base antigua sin romperla.
-- ============================================================

-- DNI de la cuenta (8 dígitos). NULL en cuentas antiguas que aún no lo registraron.
SET @sql_dni_usuario = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE usuarios ADD COLUMN dni CHAR(8) NULL AFTER usuario', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'dni');
PREPARE agregar_dni_usuario FROM @sql_dni_usuario;
EXECUTE agregar_dni_usuario;
DEALLOCATE PREPARE agregar_dni_usuario;
SET @sql_dni_unico = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE usuarios ADD UNIQUE INDEX uq_usuarios_dni (dni)', 'DO 0') FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios' AND INDEX_NAME = 'uq_usuarios_dni');
PREPARE agregar_dni_unico FROM @sql_dni_unico;
EXECUTE agregar_dni_unico;
DEALLOCATE PREPARE agregar_dni_unico;
-- Cómo se verificó el DNI: 'RENIEC/Decolecta', 'SIMULACIÓN' o 'FICHA' (copiado de la ficha del cliente).
SET @sql_dni_verificado = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE usuarios ADD COLUMN dni_verificado BOOLEAN NOT NULL DEFAULT FALSE AFTER dni', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'dni_verificado');
PREPARE agregar_dni_verificado FROM @sql_dni_verificado;
EXECUTE agregar_dni_verificado;
DEALLOCATE PREPARE agregar_dni_verificado;
SET @sql_dni_fuente = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE usuarios ADD COLUMN dni_fuente VARCHAR(30) NOT NULL DEFAULT "" AFTER dni_verificado', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'dni_fuente');
PREPARE agregar_dni_fuente FROM @sql_dni_fuente;
EXECUTE agregar_dni_fuente;
DEALLOCATE PREPARE agregar_dni_fuente;

-- DNI FICTICIOS de las cuentas de demostración (no pertenecen a personas reales).
UPDATE usuarios SET dni='10000003', dni_verificado=TRUE, dni_fuente='SIMULACIÓN' WHERE usuario='gamer'    AND dni IS NULL;
UPDATE usuarios SET dni='10000004', dni_verificado=TRUE, dni_fuente='SIMULACIÓN' WHERE usuario='prof'     AND dni IS NULL;
-- Teléfono de contacto de la cuenta (lo usa el personal; los clientes lo tienen en su ficha).
SET @sql_telefono_usuario = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE usuarios ADD COLUMN telefono VARCHAR(15) NOT NULL DEFAULT "" AFTER correo', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'telefono');
PREPARE agregar_telefono_usuario FROM @sql_telefono_usuario;
EXECUTE agregar_telefono_usuario;
DEALLOCATE PREPARE agregar_telefono_usuario;
-- Hash de contraseña PBKDF2 con sal (pbkdf2-sha256$iter$sal$hash, ~83 caracteres): se amplía la columna.
-- Los hashes SHA-256 antiguos (64) siguen valiendo y se migran solos en el siguiente login correcto.
SET @sql_ampliar_hash = (SELECT IF(COUNT(*) = 1, 'ALTER TABLE usuarios MODIFY password_hash VARCHAR(160) NOT NULL', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'usuarios' AND COLUMN_NAME = 'password_hash' AND CHARACTER_MAXIMUM_LENGTH < 160);
PREPARE ampliar_hash FROM @sql_ampliar_hash;
EXECUTE ampliar_hash;
DEALLOCATE PREPARE ampliar_hash;

-- Personal de la tienda: ya NO se siembra aquí (los hashes iniciales quedaban dentro del jar y del repositorio,
-- y una cuenta borrada reaparecía con su contraseña inicial en cada arranque). Las cuentas existentes no se tocan.
-- Para crear una cuenta del personal en una base nueva:
--   java -cp gamelab.jar com.gamelab.CrearPersonal <usuario> <dni> <ADMIN|VENDEDOR> "<Nombre completo>" <correo> [telefono]
-- Las cuentas antiguas con ficha de cliente toman el DNI de su ficha (si nadie más lo usa).
UPDATE usuarios u JOIN cliente_cuentas v ON v.usuario=u.usuario JOIN clientes c ON c.id=v.cliente_id
   SET u.dni=c.dni, u.dni_fuente='FICHA'
 WHERE u.dni IS NULL AND NOT EXISTS (SELECT 1 FROM (SELECT dni FROM usuarios WHERE dni IS NOT NULL) x WHERE x.dni=c.dni);

-- Ventas: quién registró el pedido (NULL = compra del cliente en la web) y DNI del comprador.
SET @sql_pedido_vendedor = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tienda_pedidos ADD COLUMN vendedor VARCHAR(20) NULL AFTER usuario', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tienda_pedidos' AND COLUMN_NAME = 'vendedor');
PREPARE agregar_pedido_vendedor FROM @sql_pedido_vendedor;
EXECUTE agregar_pedido_vendedor;
DEALLOCATE PREPARE agregar_pedido_vendedor;
SET @sql_pedido_dni = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tienda_pedidos ADD COLUMN dni CHAR(8) NULL AFTER vendedor', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tienda_pedidos' AND COLUMN_NAME = 'dni');
PREPARE agregar_pedido_dni FROM @sql_pedido_dni;
EXECUTE agregar_pedido_dni;
DEALLOCATE PREPARE agregar_pedido_dni;
-- Venta de mostrador visible en una cuenta web SOLO si el vendedor la vinculó (el cliente le mostró su cuenta).
-- Antes bastaba el mismo DNI, y cualquiera podía registrarse con el DNI de otra persona y ver sus compras.
SET @sql_pedido_cliente_usuario = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tienda_pedidos ADD COLUMN cliente_usuario VARCHAR(20) NULL AFTER dni', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tienda_pedidos' AND COLUMN_NAME = 'cliente_usuario');
PREPARE agregar_pedido_cliente_usuario FROM @sql_pedido_cliente_usuario;
EXECUTE agregar_pedido_cliente_usuario;
DEALLOCATE PREPARE agregar_pedido_cliente_usuario;
UPDATE tienda_pedidos p JOIN usuarios u ON u.usuario=p.usuario SET p.dni=u.dni WHERE p.dni IS NULL AND p.vendedor IS NULL AND u.dni IS NOT NULL;

-- DNI sintéticos (FICTICIOS, solo para pruebas) creados por GeneradorDniSintetico.
CREATE TABLE IF NOT EXISTS dni_sinteticos (
 dni CHAR(8) NOT NULL PRIMARY KEY,
 creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 creado_por VARCHAR(20) NOT NULL,
 usado_en VARCHAR(40) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Cotizaciones (proformas) del vendedor: no descuentan stock y valen 7 días.
CREATE TABLE IF NOT EXISTS cotizaciones (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 vendedor VARCHAR(20) NOT NULL,
 dni CHAR(8) NOT NULL,
 cliente VARCHAR(190) NOT NULL,
 creado TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 vence DATE NOT NULL,
 total DECIMAL(12,2) NOT NULL,
 FOREIGN KEY(vendedor) REFERENCES usuarios(usuario)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS cotizacion_lineas (
 cotizacion_id BIGINT NOT NULL,
 laptop_id VARCHAR(40) NOT NULL,
 modelo VARCHAR(100) NOT NULL,
 cantidad INT NOT NULL,
 precio DECIMAL(12,2) NOT NULL,
 PRIMARY KEY(cotizacion_id,laptop_id),
 FOREIGN KEY(cotizacion_id) REFERENCES cotizaciones(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ============================================================
-- 2026-11-14 · Compra realista: número de pedido, boleta/factura y envío en el Perú
-- ============================================================

-- Correlativos: GL (pedidos), B001 (boletas) y F001 (facturas). Nunca se repite un número.
CREATE TABLE IF NOT EXISTS tienda_correlativos (
 serie VARCHAR(10) PRIMARY KEY,
 ultimo INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- Columnas nuevas del pedido (se añaden juntas, solo si faltan).
SET @sql_pedido_envio = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tienda_pedidos ADD COLUMN numero VARCHAR(12) NULL AFTER id, ADD COLUMN comprobante VARCHAR(8) NOT NULL DEFAULT "BOLETA", ADD COLUMN comprobante_numero VARCHAR(14) NULL, ADD COLUMN ruc CHAR(11) NULL, ADD COLUMN razon_social VARCHAR(150) NULL, ADD COLUMN envio_tipo VARCHAR(12) NULL, ADD COLUMN departamento VARCHAR(40) NULL, ADD COLUMN provincia VARCHAR(60) NULL, ADD COLUMN distrito VARCHAR(60) NULL, ADD COLUMN entrega_desde DATE NULL, ADD COLUMN entrega_hasta DATE NULL, ADD UNIQUE INDEX uq_pedido_numero (numero), ADD UNIQUE INDEX uq_pedido_comprobante (comprobante_numero)', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tienda_pedidos' AND COLUMN_NAME = 'numero');
PREPARE agregar_pedido_envio FROM @sql_pedido_envio;
EXECUTE agregar_pedido_envio;
DEALLOCATE PREPARE agregar_pedido_envio;
-- Pedidos anteriores: reciben su número en orden de creación, y boleta si ya se pagaron.
SET @n = (SELECT COALESCE(MAX(ultimo), 0) FROM tienda_correlativos WHERE serie = 'GL');
UPDATE tienda_pedidos SET numero = CONCAT('GL-', LPAD(@n := @n + 1, 6, '0')) WHERE numero IS NULL ORDER BY creado, id;
INSERT INTO tienda_correlativos(serie, ultimo) VALUES ('GL', @n) ON DUPLICATE KEY UPDATE ultimo = GREATEST(ultimo, @n);
SET @b = (SELECT COALESCE(MAX(ultimo), 0) FROM tienda_correlativos WHERE serie = 'B001');
UPDATE tienda_pedidos SET comprobante_numero = CONCAT('B001-', LPAD(@b := @b + 1, 8, '0')) WHERE comprobante_numero IS NULL AND comprobante = 'BOLETA' AND estado NOT IN ('PENDIENTE', 'CANCELADO') ORDER BY creado, id;
INSERT INTO tienda_correlativos(serie, ultimo) VALUES ('B001', @b) ON DUPLICATE KEY UPDATE ultimo = GREATEST(ultimo, @b);
-- Campañas de descuento (Black Friday). Las fechas se guardan en hora de Lima.
CREATE TABLE IF NOT EXISTS tienda_campanas (
 id INT AUTO_INCREMENT PRIMARY KEY,
 nombre VARCHAR(60) NOT NULL,
 inicio DATETIME NOT NULL,
 fin DATETIME NOT NULL,
 habilitada TINYINT(1) NOT NULL DEFAULT 1,
 creado TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- Una regla por alcance: toda la tienda, una marca, una categoría o una laptop. limite = unidades en oferta (NULL sin límite).
CREATE TABLE IF NOT EXISTS tienda_campana_reglas (
 id INT AUTO_INCREMENT PRIMARY KEY,
 campana_id INT NOT NULL,
 alcance VARCHAR(10) NOT NULL,
 valor VARCHAR(40) NOT NULL DEFAULT '',
 porcentaje INT NOT NULL,
 limite INT NULL,
 vendidas INT NOT NULL DEFAULT 0,
 UNIQUE KEY uq_regla (campana_id, alcance, valor),
 FOREIGN KEY(campana_id) REFERENCES tienda_campanas(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO tienda_campanas(id, nombre, inicio, fin, habilitada) VALUES (1, 'Black Friday 2026', '2026-11-27 00:00:00', '2026-11-29 23:59:59', 1);
INSERT IGNORE INTO tienda_campana_reglas(campana_id, alcance, valor, porcentaje, limite) VALUES (1, 'TODO', '', 10, NULL), (1, 'CATEGORIA', 'GAMING', 20, NULL), (1, 'CATEGORIA', 'ECONOMICA', 15, NULL);
-- Cada línea recuerda el precio de lista y el descuento aplicado, para el comprobante.
SET @sql_lineas_oferta = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tienda_lineas ADD COLUMN precio_lista DECIMAL(12,2) NULL, ADD COLUMN descuento INT NULL, ADD COLUMN regla_id INT NULL', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tienda_lineas' AND COLUMN_NAME = 'precio_lista');
PREPARE agregar_lineas_oferta FROM @sql_lineas_oferta;
EXECUTE agregar_lineas_oferta;
DEALLOCATE PREPARE agregar_lineas_oferta;
SET @sql_cot_oferta = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE cotizacion_lineas ADD COLUMN precio_lista DECIMAL(12,2) NULL, ADD COLUMN descuento INT NULL', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'cotizacion_lineas' AND COLUMN_NAME = 'precio_lista');
PREPARE agregar_cot_oferta FROM @sql_cot_oferta;
EXECUTE agregar_cot_oferta;
DEALLOCATE PREPARE agregar_cot_oferta;
SET @sql_pedido_ahorro = (SELECT IF(COUNT(*) = 0, 'ALTER TABLE tienda_pedidos ADD COLUMN ahorro DECIMAL(12,2) NOT NULL DEFAULT 0, ADD COLUMN campana VARCHAR(60) NULL', 'DO 0') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tienda_pedidos' AND COLUMN_NAME = 'ahorro');
PREPARE agregar_pedido_ahorro FROM @sql_pedido_ahorro;
EXECUTE agregar_pedido_ahorro;
DEALLOCATE PREPARE agregar_pedido_ahorro;

-- Cobro real con Yape/Plin (2026-11-19): QR y datos del titular que sube el administrador, y cada pago que reporta un cliente.
CREATE TABLE IF NOT EXISTS tienda_ajustes (
 clave VARCHAR(40) PRIMARY KEY,
 valor MEDIUMTEXT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS tienda_pagos_yape (
 id INT AUTO_INCREMENT PRIMARY KEY,
 pedido_id VARCHAR(36) NOT NULL,
 app VARCHAR(8) NOT NULL,
 operacion VARCHAR(12) NOT NULL,
 captura MEDIUMBLOB NULL,
 captura_tipo VARCHAR(20) NULL,
 estado VARCHAR(14) NOT NULL DEFAULT 'POR_VERIFICAR',
 motivo VARCHAR(200) NULL,
 revisado_por VARCHAR(20) NULL,
 creado TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 revisado TIMESTAMP NULL,
 KEY idx_yape_pedido (pedido_id),
 KEY idx_yape_operacion (app, operacion),
 FOREIGN KEY (pedido_id) REFERENCES tienda_pedidos(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
