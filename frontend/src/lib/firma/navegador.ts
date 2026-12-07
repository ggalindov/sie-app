// Detección mínima del celular, solo para mostrar instrucciones adecuadas cuando falla un
// permiso. Nunca decide nada de seguridad.
export function plataforma(): "ios" | "android" | "otro" {
  if (typeof navigator === "undefined") return "otro";
  if (/iPhone|iPad|iPod/i.test(navigator.userAgent)) return "ios";
  if (/Android/i.test(navigator.userAgent)) return "android";
  return "otro";
}

// Navegadores incrustados en otras aplicaciones, que suelen bloquear cámara y ubicación.
export function esNavegadorEmbebido(): boolean {
  if (typeof navigator === "undefined") return false;
  return /FBAN|FBAV|Instagram|Line\/|; wv\)/i.test(navigator.userAgent);
}
