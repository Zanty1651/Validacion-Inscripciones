/**
 * Cloudflare Worker para envío de notificaciones por email vía SendGrid.
 * Endpoint: POST /notificar
 * Auth: Header x-api-key = WORKER_API_KEY
 */

export default {
  async fetch(request, env, ctx) {
    // Solo permitir POST
    if (request.method !== 'POST') {
      return new Response(JSON.stringify({ error: 'Método no permitido' }), {
        status: 405,
        headers: { 'Content-Type': 'application/json' }
      });
    }

    // Verificar API key
    const apiKey = request.headers.get('x-api-key');
    if (!apiKey || apiKey !== env.WORKER_API_KEY) {
      return new Response(JSON.stringify({ error: 'No autorizado' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' }
      });
    }

    // Parsear body
    let body;
    try {
      body = await request.json();
    } catch (e) {
      return new Response(JSON.stringify({ error: 'JSON inválido' }), {
        status: 400,
        headers: { 'Content-Type': 'application/json' }
      });
    }

    // Validar campos requeridos
    const { para, nombre, estado, errores, montoFinal } = body;
    if (!para || !nombre || !estado || !Array.isArray(errores) || montoFinal === undefined) {
      return new Response(JSON.stringify({ error: 'Campos requeridos faltantes' }), {
        status: 400,
        headers: { 'Content-Type': 'application/json' }
      });
    }

    // Validar email básico
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
    if (!emailRegex.test(para)) {
      return new Response(JSON.stringify({ error: 'Email inválido' }), {
        status: 400,
        headers: { 'Content-Type': 'application/json' }
      });
    }

    // Construir email
    const subject = `Resultado de tu inscripción: ${estado}`;
    const htmlContent = buildEmailHtml(nombre, estado, errores, montoFinal);
    const textContent = buildEmailText(nombre, estado, errores, montoFinal);

    // Enviar via SendGrid
    try {
      const sgResponse = await fetch('https://api.sendgrid.com/v3/mail/send', {
        method: 'POST',
        headers: {
          'Authorization': `Bearer ${env.SENDGRID_API_KEY}`,
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          personalizations: [{
            to: [{ email: para }],
            subject: subject
          }],
          from: { email: env.SENDER_EMAIL },
          content: [
            { type: 'text/plain', value: textContent },
            { type: 'text/html', value: htmlContent }
          ]
        })
      });

      if (!sgResponse.ok) {
        const errorText = await sgResponse.text();
        console.error('SendGrid error:', sgResponse.status, errorText);
        return new Response(JSON.stringify({ error: 'Error enviando email' }), {
          status: 500,
          headers: { 'Content-Type': 'application/json' }
        });
      }

      return new Response(JSON.stringify({ success: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' }
      });

    } catch (error) {
      console.error('Error enviando notificación:', error);
      return new Response(JSON.stringify({ error: 'Error interno' }), {
        status: 500,
        headers: { 'Content-Type': 'application/json' }
      });
    }
  }
};

/**
 * Construye el contenido HTML del email en español.
 */
function buildEmailHtml(nombre, estado, errores, montoFinal) {
  const estadoColor = estado === 'APROBADO' ? '#16a34a' :
                      estado === 'REVISION' ? '#ca8a04' : '#dc2626';
  const estadoLabel = estado === 'APROBADO' ? 'Aprobada' :
                      estado === 'REVISION' ? 'En revisión' : 'Rechazada';

  let erroresHtml = '';
  if (errores.length > 0) {
    erroresHtml = `
      <div style="margin-top: 16px; padding: 12px; background: #fef2f2; border-radius: 6px; border-left: 4px solid #dc2626;">
        <strong style="color: #991b1b;">Detalles:</strong>
        <ul style="margin: 8px 0 0 0; padding-left: 20px; color: #7f1d1d;">
          ${errores.map(e => `<li>${escapeHtml(e)}</li>`).join('')}
        </ul>
      </div>
    `;
  }

  const montoHtml = estado === 'APROBADO' ? `
    <div style="margin-top: 16px; padding: 12px; background: #f0fdf4; border-radius: 6px; border-left: 4px solid #16a34a;">
      <strong style="color: #166534;">Monto final: $${montoFinal.toLocaleString('es-AR', { minimumFractionDigits: 2 })}</strong>
    </div>
  ` : '';

  return `
    <!DOCTYPE html>
    <html>
    <head>
      <meta charset="utf-8">
      <meta name="viewport" content="width=device-width, initial-scale=1.0">
    </head>
    <body style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; line-height: 1.6; color: #1f2937; max-width: 600px; margin: 0 auto; padding: 20px;">
      <div style="background: white; border-radius: 12px; padding: 32px; box-shadow: 0 1px 3px rgba(0,0,0,0.1);">
        <h1 style="margin: 0 0 16px 0; color: #111827; font-size: 24px;">Resultado de tu inscripción</h1>

        <p style="margin: 0 0 16px 0; font-size: 16px;">Hola <strong>${escapeHtml(nombre)}</strong>,</p>

        <p style="margin: 0 0 16px 0;">Tu inscripción ha sido procesada con el siguiente resultado:</p>

        <div style="display: inline-block; padding: 8px 16px; border-radius: 9999px; background: ${estadoColor}20; color: ${estadoColor}; font-weight: 600; font-size: 14px; margin-bottom: 24px;">
          ${estadoLabel}
        </div>

        ${erroresHtml}
        ${montoHtml}

        <hr style="border: none; border-top: 1px solid #e5e7eb; margin: 24px 0;">

        <p style="margin: 0; font-size: 12px; color: #6b7280;">
          Este es un mensaje automático, por favor no respondas a este correo.
        </p>
      </div>
    </body>
    </html>
  `;
}

/**
 * Construye el contenido de texto plano del email en español.
 */
function buildEmailText(nombre, estado, errores, montoFinal) {
  const estadoLabel = estado === 'APROBADO' ? 'Aprobada' :
                      estado === 'REVISION' ? 'En revisión' : 'Rechazada';

  let texto = `Hola ${nombre},\n\n`;
  texto += `Tu inscripción ha sido procesada con el siguiente resultado:\n\n`;
  texto += `Estado: ${estadoLabel}\n`;

  if (errores.length > 0) {
    texto += `\nDetalles:\n`;
    errores.forEach(e => { texto += `- ${e}\n`; });
  }

  if (estado === 'APROBADO') {
    texto += `\nMonto final: $${montoFinal.toLocaleString('es-AR', { minimumFractionDigits: 2 })}\n`;
  }

  texto += `\n---\nEste es un mensaje automático, por favor no respondas a este correo.`;

  return texto;
}

/**
 * Escapa caracteres HTML para prevenir XSS.
 */
function escapeHtml(text) {
  const map = {
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#039;'
  };
  return text.replace(/[&<>"']/g, m => map[m]);
}