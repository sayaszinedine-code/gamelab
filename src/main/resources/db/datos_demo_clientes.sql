-- Clientes ficticios para exposición y pruebas del panel GameLab.
-- Se puede ejecutar más de una vez: no duplica los DNI de esta lista.
USE gamelab;

INSERT INTO clientes (dni, nombres, apellidos, correo, telefono, direccion)
SELECT d.dni, d.nombres, d.apellidos, d.correo, d.telefono, d.direccion
FROM (
  SELECT '99999001' dni, 'Andrea Demo' nombres, 'Vargas Prueba' apellidos, 'andrea.vargas@example.com' correo, '900000001' telefono, 'Av. Ejemplo 101, Lima' direccion UNION ALL
  SELECT '99999002', 'Bruno Demo', 'Rojas Prueba', 'bruno.rojas@example.com', '900000002', 'Jr. Muestra 202, Arequipa' UNION ALL
  SELECT '99999003', 'Camila Demo', 'Torres Prueba', 'camila.torres@example.com', '900000003', 'Calle Ficticia 303, Cusco' UNION ALL
  SELECT '99999004', 'Diego Demo', 'Flores Prueba', 'diego.flores@example.com', '900000004', 'Av. Prueba 404, Piura' UNION ALL
  SELECT '99999005', 'Elena Demo', 'Castro Prueba', 'elena.castro@example.com', '900000005', 'Jr. Catálogo 505, Trujillo' UNION ALL
  SELECT '99999006', 'Fabio Demo', 'Mendoza Prueba', 'fabio.mendoza@example.com', '900000006', 'Calle Simulada 606, Chiclayo' UNION ALL
  SELECT '99999007', 'Gabriela Demo', 'Paredes Prueba', 'gabriela.paredes@example.com', '900000007', 'Av. Laptops 707, Huancayo' UNION ALL
  SELECT '99999008', 'Hugo Demo', 'Salazar Prueba', 'hugo.salazar@example.com', '900000008', 'Jr. Gaming 808, Ica' UNION ALL
  SELECT '99999009', 'Ines Demo', 'Navarro Prueba', 'ines.navarro@example.com', '900000009', 'Calle Comparador 909, Tacna' UNION ALL
  SELECT '99999010', 'Javier Demo', 'Cruz Prueba', 'javier.cruz@example.com', '900000010', 'Av. Tecnología 110, Puno' UNION ALL
  SELECT '99999011', 'Kiara Demo', 'Medina Prueba', 'kiara.medina@example.com', '900000011', 'Jr. Hardware 211, Lima' UNION ALL
  SELECT '99999012', 'Luis Demo', 'Herrera Prueba', 'luis.herrera@example.com', '900000012', 'Calle Modelo 312, Arequipa'
) AS d
WHERE NOT EXISTS (SELECT 1 FROM clientes c WHERE c.dni = d.dni);
