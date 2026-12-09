// Textos de aviso al archivar o desarchivar un documento de firma: explican qué pasa en cada
// caso, según el estado en el que está el documento.
const FIRMADOS = ["SELLADO", "REMITIDO", "ENCRIPTADO"];
const CERRADOS = ["ANULADO", "CANCELADO"];

export function textoConfirmarArchivar(estado: string, nombre: string): string {
  const encabezado = `¿Archivar "${nombre}"?\n\n`;
  if (FIRMADOS.includes(estado)) {
    return (
      encabezado +
      "• El documento firmado sigue siendo válido: su estado legal no cambia.\n" +
      "• Mientras esté archivado nadie podrá descargarlo ni abrirlo, ni desde el panel ni con los enlaces de las partes.\n" +
      "• Podrás desarchivarlo cuando quieras y vuelve a estar disponible."
    );
  }
  if (CERRADOS.includes(estado)) {
    return (
      encabezado +
      "• Sale del listado principal y lo verás en «Ver archivados».\n" +
      "• Mientras esté archivado no se podrá descargar ni abrir.\n" +
      "• Podrás desarchivarlo cuando quieras."
    );
  }
  return (
    encabezado +
    "• El proceso de firma se INTERRUMPE: los enlaces ya enviados a las partes dejan de funcionar y no se enviarán recordatorios.\n" +
    "• El documento no se anula: queda en pausa y el plazo de vencimiento no corre.\n" +
    "• Mientras esté archivado nadie podrá abrirlo ni firmarlo.\n" +
    "• Si lo desarchivas, el proceso continúa: se le envía un enlace nuevo a quien le tocaba firmar."
  );
}

export function textoConfirmarDesarchivar(estado: string, nombre: string): string {
  const encabezado = `¿Sacar "${nombre}" de archivados?\n\n`;
  if (FIRMADOS.includes(estado)) {
    return encabezado + "• El documento vuelve a estar disponible para descargar y abrir, tanto en el panel como con los enlaces de las partes.";
  }
  if (CERRADOS.includes(estado)) {
    return encabezado + "• Vuelve al listado principal.";
  }
  return (
    encabezado +
    "• El proceso de firma continúa donde iba.\n" +
    "• Se envía un enlace nuevo, por su canal, a la parte a quien le tocaba firmar; el enlace anterior queda sin efecto.\n" +
    "• El plazo de vencimiento vuelve a empezar."
  );
}

export function resultadoArchivar(estado: string): { titulo: string; detalle: string } {
  if (FIRMADOS.includes(estado)) {
    return { titulo: "Documento archivado.", detalle: "Mientras esté archivado no se puede descargar ni abrir." };
  }
  if (CERRADOS.includes(estado)) {
    return { titulo: "Documento archivado.", detalle: "Lo encuentras en «Ver archivados»." };
  }
  return {
    titulo: "Documento archivado y proceso interrumpido.",
    detalle: "Los enlaces de las partes quedaron sin efecto. Si lo desarchivas, el proceso continúa.",
  };
}

export function resultadoDesarchivar(estado: string): { titulo: string; detalle: string } {
  if (FIRMADOS.includes(estado)) {
    return { titulo: "Documento desarchivado.", detalle: "Vuelve a estar disponible para descargar." };
  }
  if (CERRADOS.includes(estado)) {
    return { titulo: "Documento desarchivado.", detalle: "Volvió al listado principal." };
  }
  return {
    titulo: "Documento desarchivado: el proceso continúa.",
    detalle: "Se envió un enlace nuevo a quien le tocaba firmar.",
  };
}
