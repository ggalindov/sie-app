"use client";

import { useEffect, useRef, useState, type FormEvent } from "react";
import { createPortal } from "react-dom";
import { Lifebuoy, PaperPlaneTilt, WhatsappLogo, X } from "@phosphor-icons/react";
import { ApiError, preguntarAyuda, type TurnoAyuda } from "@/lib/admin-api";
import { useAuth } from "@/lib/auth-context";
import { cn } from "@/lib/utils";

type Mensaje = TurnoAyuda & { derivar?: boolean; whatsapp?: string };

const SUGERENCIAS = [
  "¿Cómo envío un documento a firmar?",
  "¿Cómo subo o ajusto mi firma?",
  "¿Cómo sé qué firmas faltan?",
  "¿Cómo funciona el seguimiento de un caso?",
];

const SALUDO: Mensaje = {
  rol: "ASISTENTE",
  contenido:
    "Hola, soy el asistente de ayuda del panel. Pregúntame cómo funciona cualquier parte del sistema o cómo resolver algo. Si es algo avanzado, te conecto con soporte por WhatsApp.",
};

// Botón de ayuda (junto a la campanita) y panel de chat con el asistente. El asistente solo
// conoce el manual del sistema; lo avanzado lo remite al WhatsApp de soporte.
export function AyudaAsistente({ variante = "oscura" }: { variante?: "oscura" | "clara" }) {
  const { sesion } = useAuth();
  const [abierto, setAbierto] = useState(false);
  const [montado, setMontado] = useState(false);
  const [mensajes, setMensajes] = useState<Mensaje[]>([SALUDO]);
  const [texto, setTexto] = useState("");
  const [enviando, setEnviando] = useState(false);
  const finRef = useRef<HTMLDivElement>(null);

  useEffect(() => setMontado(true), []);
  useEffect(() => {
    finRef.current?.scrollIntoView({ behavior: "smooth", block: "end" });
  }, [mensajes, enviando, abierto]);

  async function enviar(pregunta: string) {
    const limpia = pregunta.trim();
    if (!limpia || enviando) return;
    const historial: TurnoAyuda[] = mensajes
      .filter((m) => m !== SALUDO)
      .map((m) => ({ rol: m.rol, contenido: m.contenido }));
    setMensajes((m) => [...m, { rol: "USUARIO", contenido: limpia }]);
    setTexto("");
    setEnviando(true);
    try {
      const r = await preguntarAyuda(limpia, historial);
      setMensajes((m) => [
        ...m,
        { rol: "ASISTENTE", contenido: r.respuesta, derivar: r.derivarSoporte, whatsapp: r.whatsappSoporte, },
      ]);
    } catch (err) {
      setMensajes((m) => [
        ...m,
        {
          rol: "ASISTENTE",
          contenido: err instanceof ApiError ? err.message : "No pude responder en este momento. Escríbele a soporte por WhatsApp.",
          derivar: true,
          whatsapp: "573126029742",
        },
      ]);
    } finally {
      setEnviando(false);
    }
  }

  function enlaceWhatsapp(numero: string, indice: number) {
    // Lleva la pregunta que originó la derivación para que soporte tenga contexto.
    const pregunta = [...mensajes.slice(0, indice)].reverse().find((m) => m.rol === "USUARIO")?.contenido ?? "";
    const quien = sesion?.nombre ? ` Soy ${sesion.nombre}.` : "";
    const resumen = `Hola, necesito ayuda con el panel de SIE Jurídicos.${quien} ${pregunta}`.trim();
    return `https://wa.me/${numero}?text=${encodeURIComponent(resumen.slice(0, 600))}`;
  }

  const panel = abierto && (
    <div
      role="dialog"
      aria-label="Asistente de ayuda"
      className="fixed inset-x-3 bottom-3 z-[80] flex h-[min(560px,calc(100vh-1.5rem))] flex-col overflow-hidden rounded-2xl border border-line bg-surface shadow-2xl sm:inset-x-auto sm:bottom-5 sm:left-24 sm:w-[380px]"
    >
      <div className="flex items-center justify-between gap-3 bg-night px-4 py-3 text-night-ink">
        <div className="flex items-center gap-2">
          <span className="flex h-8 w-8 items-center justify-center rounded-full bg-gold/20 ring-1 ring-gold/40">
            <Lifebuoy className="h-4 w-4 text-gold" weight="bold" />
          </span>
          <div>
            <p className="text-sm font-semibold leading-tight">Asistente de ayuda</p>
            <p className="text-[11px] text-night-ink/60">Soporte del panel, 24/7</p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setAbierto(false)}
          aria-label="Cerrar ayuda"
          className="flex h-8 w-8 items-center justify-center rounded-full text-night-ink/70 hover:bg-white/10"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      <div className="min-h-0 flex-1 space-y-3 overflow-y-auto bg-paper px-4 py-4">
        {mensajes.map((m, i) => (
          <div key={i} className={cn("flex flex-col", m.rol === "USUARIO" ? "items-end" : "items-start")}>
            <div
              className={cn(
                "max-w-[88%] whitespace-pre-wrap rounded-2xl px-3.5 py-2.5 text-sm leading-relaxed",
                m.rol === "USUARIO" ? "bg-gold text-ink-fixed" : "border border-line bg-surface text-ink",
              )}
            >
              {m.contenido}
            </div>
            {m.derivar && m.whatsapp && (
              <a
                href={enlaceWhatsapp(m.whatsapp, i)}
                target="_blank"
                rel="noopener noreferrer"
                className="mt-2 inline-flex items-center gap-1.5 rounded-full bg-emerald-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-emerald-700"
              >
                <WhatsappLogo className="h-4 w-4" weight="fill" />
                Escribir a soporte por WhatsApp
              </a>
            )}
          </div>
        ))}
        {mensajes.length === 1 && (
          <div className="flex flex-wrap gap-2 pt-1">
            {SUGERENCIAS.map((s) => (
              <button
                key={s}
                type="button"
                onClick={() => enviar(s)}
                className="rounded-full border border-line bg-surface px-3 py-1.5 text-left text-xs text-ink-soft hover:border-gold hover:text-ink"
              >
                {s}
              </button>
            ))}
          </div>
        )}
        {enviando && <p className="text-xs text-ink-soft">Escribiendo...</p>}
        <div ref={finRef} />
      </div>

      <form
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          enviar(texto);
        }}
        className="flex items-center gap-2 border-t border-line bg-surface p-3"
      >
        <input
          value={texto}
          onChange={(e) => setTexto(e.target.value)}
          maxLength={1000}
          placeholder="Escribe tu pregunta..."
          className="min-w-0 flex-1 rounded-full border border-line bg-paper px-4 py-2 text-sm outline-none focus:border-gold"
        />
        <button
          type="submit"
          disabled={enviando || !texto.trim()}
          aria-label="Enviar pregunta"
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gold text-ink-fixed disabled:opacity-40"
        >
          <PaperPlaneTilt className="h-4 w-4" weight="fill" />
        </button>
      </form>
    </div>
  );

  return (
    <>
      <button
        type="button"
        onClick={() => setAbierto((v) => !v)}
        aria-label="Ayuda"
        title="Ayuda: pregúntale al asistente"
        className={cn(
          "relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition-colors",
          variante === "oscura" ? "text-night-ink/80 hover:bg-white/10 hover:text-night-ink" : "text-ink/70 hover:bg-ink/5 hover:text-ink",
        )}
      >
        <Lifebuoy weight={abierto ? "fill" : "regular"} className="h-5 w-5" />
      </button>
      {montado && panel ? createPortal(panel, document.body) : null}
    </>
  );
}
