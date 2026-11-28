/* Reglas compartidas por el formulario y las pruebas del navegador. El servidor las repite. */
window.ClienteValidation = (() => {
  function correoValido(correo) {
    const partes = correo.split('@');
    if (partes.length !== 2 || partes[0].length > 64 || !/^[A-Za-z0-9!#$%&'*+/=?^_`{|}~.-]+$/.test(partes[0]) || partes[0].startsWith('.') || partes[0].endsWith('.') || partes[0].includes('..')) return false;
    const dominio = partes[1].split('.');
    return dominio.length >= 2 && dominio.every(etiqueta => /^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?$/.test(etiqueta)) && /^[A-Za-z]{2,63}$/.test(dominio.at(-1));
  }
  function error(campo, valor) {
    const limites = {dni:8, nombres:80, apellidos:100, correo:150, telefono:9, direccion:200};
    if (!['dni', 'correo', 'telefono'].includes(campo)) valor = valor.trim();
    if (campo !== 'direccion' && !valor) return 'Completa este campo.';
    if (valor.length > limites[campo]) return `Máximo ${limites[campo]} caracteres.`;
    if (campo === 'dni' && !/^[0-9]{8}$/.test(valor)) return 'El DNI debe tener exactamente 8 dígitos, sin espacios ni letras.';
    if (campo === 'telefono' && !/^[0-9]{9}$/.test(valor)) return 'El teléfono debe tener exactamente 9 dígitos, sin espacios ni +51.';
    if (campo === 'correo' && !correoValido(valor)) return 'Escribe usuario@dominio.ext, sin espacios ni puntos consecutivos.';
    if (['nombres','apellidos'].includes(campo) && (valor.length < 2 || !/^[\p{L}\p{M}]+(?:[ '’\-][\p{L}\p{M}]+)*$/u.test(valor))) return 'Usa al menos 2 caracteres: letras y separadores de nombres, sin números ni espacios dobles.';
    return '';
  }
  return {error};
})();
