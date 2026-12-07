"use client";

import { useRef, useState, type PointerEvent as ReactPointerEvent } from "react";
import { Eraser } from "@phosphor-icons/react";

export type PuntoTrazo = { x: number; y: number; t: number; p: number };

// Lienzo de firma manuscrita, reutilizado tanto en "Mi firma" (perfil de staff) como en el
// wizard público del firmante. Captura el trazo vectorial (x/y/tiempo/presión) además del
// PNG final -- el trazo es evidencia adicional (ver EvidenceCaptureService en el backend),
// nunca se expone por ningún endpoint público, solo se envía cifrado al firmar.
// En píxeles internos del lienzo (el doble de los de pantalla).
const RECORRIDO_MINIMO = 120;

export function SignatureCanvas({
  onCambio,
  ancho = 640,
  alto = 220,
}: {
  onCambio: (png: Blob | null, trazo: PuntoTrazo[] | null) => void;
  ancho?: number;
  alto?: number;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const dibujando = useRef(false);
  const trazoActual = useRef<PuntoTrazo[]>([]);
  const trazoCompleto = useRef<PuntoTrazo[]>([]);
  const recorrido = useRef(0);
  const [vacio, setVacio] = useState(true);

  function coordenadas(e: ReactPointerEvent<HTMLCanvasElement>) {
    const canvas = canvasRef.current!;
    const rect = canvas.getBoundingClientRect();
    return {
      x: ((e.clientX - rect.left) / rect.width) * canvas.width,
      y: ((e.clientY - rect.top) / rect.height) * canvas.height,
      t: Date.now(),
      p: e.pressure || 0.5,
    };
  }

  // El lienzo interno toma la misma proporción que se ve en pantalla. Con un tamaño fijo, en
  // un celular la firma quedaba estirada a lo ancho en el documento final.
  function ajustarLienzo() {
    const canvas = canvasRef.current!;
    const rect = canvas.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    canvas.width = Math.round(rect.width * 2);
    canvas.height = Math.round(rect.height * 2);
  }

  function onPointerDown(e: ReactPointerEvent<HTMLCanvasElement>) {
    if (trazoCompleto.current.length === 0) ajustarLienzo();
    e.currentTarget.setPointerCapture(e.pointerId);
    dibujando.current = true;
    const punto = coordenadas(e);
    trazoActual.current = [punto];
    const ctx = canvasRef.current!.getContext("2d")!;
    ctx.beginPath();
    ctx.moveTo(punto.x, punto.y);
    setVacio(false);
  }

  function onPointerMove(e: ReactPointerEvent<HTMLCanvasElement>) {
    if (!dibujando.current) return;
    const punto = coordenadas(e);
    const anterior = trazoActual.current[trazoActual.current.length - 1];
    recorrido.current += Math.hypot(punto.x - anterior.x, punto.y - anterior.y);
    trazoActual.current.push(punto);
    const ctx = canvasRef.current!.getContext("2d")!;
    ctx.lineWidth = 4.8;
    ctx.lineCap = "round";
    ctx.lineJoin = "round";
    ctx.strokeStyle = "#1a1a1a";
    ctx.lineTo(punto.x, punto.y);
    ctx.stroke();
  }

  function onPointerUp() {
    if (!dibujando.current) return;
    dibujando.current = false;
    trazoCompleto.current = [...trazoCompleto.current, ...trazoActual.current];
    emitir();
  }

  function emitir() {
    // Un toque suelto no es una firma: sin recorrido suficiente se sigue considerando vacío.
    if (recorrido.current < RECORRIDO_MINIMO) {
      onCambio(null, null);
      return;
    }
    const canvas = canvasRef.current!;
    canvas.toBlob((blob) => onCambio(blob, trazoCompleto.current), "image/png");
  }

  function limpiar() {
    const canvas = canvasRef.current!;
    const ctx = canvas.getContext("2d")!;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    trazoCompleto.current = [];
    recorrido.current = 0;
    setVacio(true);
    onCambio(null, null);
  }

  return (
    <div>
      <div className="relative overflow-hidden rounded-xl border border-dashed border-line bg-white">
        <canvas
          ref={canvasRef}
          width={ancho}
          height={alto}
          className="h-[180px] w-full touch-none sm:h-[220px]"
          onPointerDown={onPointerDown}
          onPointerMove={onPointerMove}
          onPointerUp={onPointerUp}
          onPointerCancel={onPointerUp}
        />
        {vacio && (
          <p className="pointer-events-none absolute inset-0 flex items-center justify-center text-sm text-ink-soft/50">
            Firma aquí con el mouse, el dedo o el lápiz óptico
          </p>
        )}
      </div>
      <button
        type="button"
        onClick={limpiar}
        className="mt-2 inline-flex items-center gap-1.5 text-xs font-medium text-ink-soft hover:text-ink"
      >
        <Eraser className="h-3.5 w-3.5" weight="light" /> Limpiar y empezar de nuevo
      </button>
    </div>
  );
}
