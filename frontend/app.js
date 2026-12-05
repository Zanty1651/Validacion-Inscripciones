/**
 * Frontend para Validador de Inscripciones.
 * Comunica con el backend API y muestra resultados.
 */

// Configuración (inyectada por config.js)
const API_BASE_URL = window.API_BASE_URL || 'http://localhost:8080/api';

// Estado de la app
let inscripcionesCache = [];

// Elementos DOM
const form = document.getElementById('inscripcionForm');
const submitBtn = document.getElementById('submitBtn');
const resultSection = document.getElementById('resultSection');
const estadoBadge = document.getElementById('estadoBadge');
const estadoValue = document.getElementById('estadoValue');
const herramientasValue = document.getElementById('herramientasValue');
const erroresGroup = document.getElementById('erroresGroup');
const erroresList = document.getElementById('erroresList');
const datosNormalizados = document.getElementById('datosNormalizados');
const dictamenJson = document.getElementById('dictamenJson');
const inscripcionesBody = document.getElementById('inscripcionesBody');

// Inicialización
document.addEventListener('DOMContentLoaded', () => {
  cargarInscripciones();
  form.addEventListener('submit', handleSubmit);
});

/**
 * Maneja el envío del formulario.
 */
async function handleSubmit(event) {
  event.preventDefault();

  const formData = new FormData(form);
  const requestData = {
    nombre: formData.get('nombre') || null,
    email: formData.get('email') || null,
    codigo_promocional: formData.get('codigo_promocional') || null,
    monto: formData.get('monto') ? parseFloat(formData.get('monto')) : null
  };

  // Validación básica cliente (opcional, el backend valida todo)
  if (!requestData.nombre || !requestData.email || requestData.monto === null) {
    alert('Por favor completa todos los campos obligatorios');
    return;
  }

  setLoading(true);

  try {
    const response = await fetch(`${API_BASE_URL}/inscripciones`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(requestData)
    });

    if (!response.ok) {
      throw new Error(`Error HTTP: ${response.status}`);
    }

    const data = await response.json();
    mostrarResultado(data.dictamen);

    // Recargar lista si fue aprobado
    if (data.dictamen.estado === 'APROBADO') {
      await cargarInscripciones();
    }
  } catch (error) {
    console.error('Error:', error);
    alert('Error al procesar la inscripción: ' + error.message);
  } finally {
    setLoading(false);
  }
}

/**
 * Muestra el resultado del dictamen en la UI.
 */
function mostrarResultado(dictamen) {
  resultSection.style.display = 'block';

  // Badge de estado
  estadoBadge.textContent = dictamen.estado;
  estadoBadge.className = 'estado-badge ' + dictamen.estado.toLowerCase();

  // Valor de estado
  estadoValue.textContent = dictamen.estado;

  // Herramientas usadas
  if (dictamen.herramientas_usadas.length > 0) {
    herramientasValue.textContent = dictamen.herramientas_usadas.join(', ');
  } else {
    herramientasValue.textContent = 'Ninguna (validación local falló)';
  }

  // Errores
  if (dictamen.errores.length > 0) {
    erroresGroup.style.display = 'block';
    erroresList.innerHTML = dictamen.errores.map(e => `<li>${escapeHtml(e)}</li>`).join('');
  } else {
    erroresGroup.style.display = 'none';
  }

  // Datos normalizados
  datosNormalizados.textContent = JSON.stringify(dictamen.datos_normalizados, null, 2);

  // Dictamen completo
  dictamenJson.textContent = JSON.stringify(dictamen, null, 2);

  // Scroll al resultado
  resultSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

/**
 * Carga la lista de inscripciones aprobadas.
 */
async function cargarInscripciones() {
  try {
    const response = await fetch(`${API_BASE_URL}/inscripciones`);
    if (!response.ok) throw new Error('Error cargando inscripciones');

    inscripcionesCache = await response.json();
    renderTablaInscripciones();
  } catch (error) {
    console.error('Error cargando inscripciones:', error);
    inscripcionesBody.innerHTML = `<tr><td colspan="8" class="empty">Error al cargar: ${escapeHtml(error.message)}</td></tr>`;
  }
}

/**
 * Renderiza la tabla de inscripciones.
 */
function renderTablaInscripciones() {
  if (inscripcionesCache.length === 0) {
    inscripcionesBody.innerHTML = '<tr><td colspan="8" class="empty">No hay inscripciones aprobadas aún</td></tr>';
    return;
  }

  inscripcionesBody.innerHTML = inscripcionesCache.map(ins => `
    <tr>
      <td>${ins.id}</td>
      <td>${escapeHtml(ins.nombre)}</td>
      <td>${escapeHtml(ins.email)}</td>
      <td>${ins.codigo_promocional ? escapeHtml(ins.codigo_promocional) : '-'}</td>
      <td>${ins.descuento_aplicado > 0 ? ins.descuento_aplicado + '%' : '-'}</td>
      <td>$${formatearMonto(ins.monto_original)}</td>
      <td><strong>$${formatearMonto(ins.monto_final)}</strong></td>
      <td>${formatearFecha(ins.fecha_creacion)}</td>
    </tr>
  `).join('');
}

/**
 * Formatea un número como moneda (es-AR).
 */
function formatearMonto(valor) {
  if (valor === null || valor === undefined) return '-';
  const num = typeof valor === 'string' ? parseFloat(valor) : valor;
  return num.toLocaleString('es-AR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/**
 * Formatea fecha ISO a formato legible.
 */
function formatearFecha(fechaISO) {
  if (!fechaISO) return '-';
  try {
    const fecha = new Date(fechaISO);
    return fecha.toLocaleDateString('es-AR', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });
  } catch {
    return fechaISO;
  }
}

/**
 * Escapa HTML para prevenir XSS.
 */
function escapeHtml(text) {
  if (text === null || text === undefined) return '';
  const map = {
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#039;'
  };
  return String(text).replace(/[&<>"']/g, m => map[m]);
}

/**
 * Activa/desactiva estado de carga.
 */
function setLoading(loading) {
  submitBtn.disabled = loading;
  submitBtn.textContent = loading ? 'Procesando...' : 'Validar y registrar';
}