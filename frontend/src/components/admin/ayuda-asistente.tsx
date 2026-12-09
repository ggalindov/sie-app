"use client";

import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  ArrowCounterClockwise,
  CalendarCheck,
  FileText,
  Headset,
  Lifebuoy,
  MagnifyingGlass,
  PaperPlaneTilt,
  PenNib,
  Sparkle,
  WhatsappLogo,
  X,
} from "@phosphor-icons/react";
import { ApiError, preguntarAyuda, type TurnoAyuda } from "@/lib/admin-api";
import { useAuth } from "@/lib/auth-context";
import { cn } from "@/lib/utils";

type Mensaje = TurnoAyuda & { id: number; derivar?: boolean; whatsapp?: string };

const LARGO_MAXIMO = 500;
const WHATSAPP_RESPALDO = "573126029742";

const SUGERENCIAS: { texto: string; icono: typeof FileText }[] = [
  { texto: "¿Cómo envío un documento a firmar?", icono: FileText },
  { texto: "¿Cómo sé qué firmas faltan?", icono: PenNib },
  { texto: "¿Cómo funciona el seguimiento de un caso?", icono: MagnifyingGlass },
  { texto: "¿Cómo agendo una reunión con un cliente?", icono: CalendarCheck },
];

// Convierte el texto plano del asistente en párrafos y pasos numerados bien presentados.
function Contenido({ texto }: { texto: string }) {
  const bloques: ReactNode[] = [];
  let pasos: { n: string; t: string }[] = [];
  const cerrarPasos = (clave: string) => {
    if (!pasos.length) return;
    bloques.push(
      <ol key={clave} className="my-1.5 space-y-1.5">
        {pasos.map((p, i) => (
          <li key={i} className="flex items-start gap-2">
            <span className="mt-0.5 flex h-[18px] w-[18px] shrink-0 items-center justify-center rounded-full bg-gold/25 text-[10px] font-bold text-gold-deep">
              {p.n}
            </span>
            <span>{p.t}</span>
          </li>
        ))}
      </ol>,
    );
    pasos = [];
  };
  texto.split("\n").forEach((linea, i) => {
    const m = linea.match(/^\s*(\d{1,2})[.)]\s+(.*)$/);
    if (m) {
      pasos.push({ n: m[1], t: m[2] });
      return;
    }
    cerrarPasos(`o${i}`);
    if (linea.trim()) bloques.push(<p key={`p${i}`}>{linea.trim()}</p>);
  });
  cerrarPasos("fin");
  return <div className="space-y-1.5">{bloques}</div>;
}

function Avatar({ className }: { className?: string }) {
  return (
    <span
      className={cn(
        "flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-gold to-gold-deep text-ink-fixed shadow-sm",
        className,
      )}
    >
      <Sparkle className="h-3.5 w-3.5" weight="fill" />
    </span>
  );
}

// Botón de ayuda (junto a la campanita) y panel de chat con el asistente. El asistente solo
// conoce el manual del sistema; lo avanzado lo remite al WhatsApp de soporte.
export function AyudaAsistente({ variante = "oscura" }: { variante?: "oscura" | "clara" }) {
  const { sesion } = useAuth();
  const [abierto, setAbierto] = useState(false);
  const [montado, setMontado] = useState(false);
  const [mensajes, setMensajes] = useState<Mensaje[]>([]);
  const [texto, setTexto] = useState("");
  const [enviando, setEnviando] = useState(false);
  const finRef = useRef<HTMLDivElement>(null);
  const entradaRef = useRef<HTMLInputElement>(null);
  const contador = useRef(0);

  useEffect(() => setMontado(true), []);
  useEffect(() => {
    finRef.current?.scrollIntoView({ behavior: "smooth", block: "end" });
  }, [mensajes, enviando, abierto]);
  useEffect(() => {
    if (abierto) setTimeout(() => entradaRef.current?.focus(), 250);
  }, [abierto]);
  useEffect(() => {
    if (!abierto) return;
    const alTeclear = (e: globalThis.KeyboardEvent) => e.key === "Escape" && setAbierto(false);
    window.addEventListener("keydown", alTeclear);
    return () => window.removeEventListener("keydown", alTeclear);
  }, [abierto]);

  const nombre = sesion?.nombre?.split(" ")[0];

  async function enviar(pregunta: string) {
    const limpia = pregunta.trim().slice(0, LARGO_MAXIMO);
    if (!limpia || enviando) return;
    const historial: TurnoAyuda[] = mensajes.map((m) => ({ rol: m.rol, contenido: m.contenido }));
    setMensajes((m) => [...m, { id: ++contador.current, rol: "USUARIO", contenido: limpia }]);
    setTexto("");
    setEnviando(true);
    try {
      const r = await preguntarAyuda(limpia, historial);
      setMensajes((m) => [
        ...m,
        { id: ++contador.current, rol: "ASISTENTE", contenido: r.respuesta, derivar: r.derivarSoporte, whatsapp: r.whatsappSoporte },
      ]);
    } catch (err) {
      setMensajes((m) => [
        ...m,
        {
          id: ++contador.current,
          rol: "ASISTENTE",
          contenido: err instanceof ApiError ? err.message : "No pude responder en este momento. Escríbele a soporte por WhatsApp.",
          derivar: true,
          whatsapp: WHATSAPP_RESPALDO,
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

  function alTeclear(e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      enviar(texto);
    }
  }

  const panel = (
    <AnimatePresence>
      {abierto && (
        <motion.div
          key="panel-ayuda"
          role="dialog"
          aria-label="Asistente de ayuda"
          initial={{ opacity: 0, y: 16, scale: 0.97 }}
          animate={{ opacity: 1, y: 0, scale: 1 }}
          exit={{ opacity: 0, y: 12, scale: 0.97 }}
          transition={{ type: "spring", stiffness: 380, damping: 32 }}
          className="fixed inset-x-3 bottom-3 z-[80] flex h-[min(620px,calc(100vh-1.5rem))] flex-col overflow-hidden rounded-3xl border border-line bg-surface shadow-[0_24px_70px_-12px_rgba(20,16,8,0.45)] sm:inset-x-auto sm:bottom-5 sm:left-24 sm:w-[400px]"
        >
          {/* Encabezado */}
          <div className="relative overflow-hidden bg-night px-5 pb-4 pt-4 text-night-ink">
            <div
              aria-hidden="true"
              className="pointer-events-none absolute inset-0"
              style={{ backgroundImage: "radial-gradient(260px circle at 0% 0%, rgba(217,169,37,0.30), transparent 65%)" }}
            />
            <div className="relative flex items-center gap-3">
              <span className="relative flex h-11 w-11 items-center justify-center rounded-full bg-gradient-to-br from-gold to-gold-deep text-ink-fixed shadow-md">
                <Sparkle className="h-5 w-5" weight="fill" />
                <span className="absolute -bottom-0.5 -right-0.5 h-3 w-3 rounded-full bg-emerald-400 ring-2 ring-night" />
              </span>
              <div className="min-w-0 flex-1">
                <p className="font-display text-base font-semibold leading-tight">Asistente SIE</p>
                <p className="text-xs text-night-ink/65">En línea · soporte del panel, 24/7</p>
              </div>
              {mensajes.length > 0 && (
                <button
                  type="button"
                  onClick={() => setMensajes([])}
                  aria-label="Nueva conversación"
                  title="Nueva conversación"
                  className="flex h-8 w-8 items-center justify-center rounded-full text-night-ink/70 transition-colors hover:bg-white/10 hover:text-night-ink"
                >
                  <ArrowCounterClockwise className="h-4 w-4" weight="bold" />
                </button>
              )}
              <button
                type="button"
                onClick={() => setAbierto(false)}
                aria-label="Cerrar ayuda"
                className="flex h-8 w-8 items-center justify-center rounded-full text-night-ink/70 transition-colors hover:bg-white/10 hover:text-night-ink"
              >
                <X className="h-4 w-4" weight="bold" />
              </button>
            </div>
          </div>

          {/* Conversación */}
          <div className="min-h-0 flex-1 overflow-y-auto bg-paper px-4 py-4">
            {mensajes.length === 0 ? (
              <div className="flex h-full flex-col">
                <div className="mb-4 flex flex-col items-center pt-2 text-center">
                  <span className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-br from-gold-pale to-gold/40 text-gold-deep shadow-inner">
                    <Lifebuoy className="h-7 w-7" weight="duotone" />
                  </span>
                  <p className="font-display text-lg font-semibold text-ink">
                    {nombre ? `Hola, ${nombre}` : "Hola"}, ¿en qué te ayudo?
                  </p>
                  <p className="mt-1 max-w-[290px] text-xs leading-relaxed text-ink-soft">
                    Pregúntame cómo funciona cualquier parte del sistema o cómo resolver algo. Si es algo avanzado, te conecto con soporte.
                  </p>
                </div>
                <div className="grid gap-2">
                  {SUGERENCIAS.map(({ texto: s, icono: Icono }) => (
                    <button
                      key={s}
                      type="button"
                      onClick={() => enviar(s)}
                      className="group flex items-center gap-3 rounded-2xl border border-line bg-surface px-3.5 py-3 text-left text-[13px] text-ink transition-all hover:-translate-y-px hover:border-gold hover:shadow-sm"
                    >
                      <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-gold/15 text-gold-deep transition-colors group-hover:bg-gold/30">
                        <Icono className="h-4 w-4" weight="bold" />
                      </span>
                      {s}
                    </button>
                  ))}
                </div>
              </div>
            ) : (
              <div className="space-y-4">
                {mensajes.map((m, i) => (
                  <motion.div
                    key={m.id}
                    initial={{ opacity: 0, y: 8 }}
                    animate={{ opacity: 1, y: 0 }}
                    transition={{ duration: 0.22, ease: "easeOut" }}
                    className={cn("flex gap-2", m.rol === "USUARIO" ? "justify-end" : "justify-start")}
                  >
                    {m.rol === "ASISTENTE" && <Avatar className="mt-0.5" />}
                    <div className={cn("flex min-w-0 max-w-[85%] flex-col", m.rol === "USUARIO" ? "items-end" : "items-start")}>
                      <div
                        className={cn(
                          "px-3.5 py-2.5 text-[13px] leading-relaxed shadow-sm",
                          m.rol === "USUARIO"
                            ? "rounded-2xl rounded-br-md bg-gradient-to-br from-gold to-gold-deep text-ink-fixed"
                            : "rounded-2xl rounded-bl-md border border-line bg-surface text-ink",
                        )}
                      >
                        {m.rol === "ASISTENTE" ? <Contenido texto={m.contenido} /> : m.contenido}
                      </div>
                      {m.derivar && m.whatsapp && (
                        <a
                          href={enlaceWhatsapp(m.whatsapp, i)}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="mt-2 flex w-full items-center gap-3 rounded-2xl border border-emerald-200 bg-emerald-50 px-3.5 py-3 transition-colors hover:bg-emerald-100"
                        >
                          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-emerald-600 text-white">
                            <Headset className="h-4 w-4" weight="bold" />
                          </span>
                          <span className="min-w-0 flex-1">
                            <span className="block text-[13px] font-semibold text-emerald-900">¿Prefieres hablar con una persona?</span>
                            <span className="block text-[11px] text-emerald-800/80">Escribe a soporte por WhatsApp con tu pregunta lista</span>
                          </span>
                          <WhatsappLogo className="h-5 w-5 shrink-0 text-emerald-700" weight="fill" />
                        </a>
                      )}
                    </div>
                  </motion.div>
                ))}
                {enviando && (
                  <div className="flex items-end gap-2">
                    <Avatar />
                    <div className="flex items-center gap-1 rounded-2xl rounded-bl-md border border-line bg-surface px-4 py-3 shadow-sm">
                      {[0, 1, 2].map((n) => (
                        <span
                          key={n}
                          className="h-1.5 w-1.5 animate-bounce rounded-full bg-gold-deep/70"
                          style={{ animationDelay: `${n * 140}ms` }}
                        />
                      ))}
                    </div>
                  </div>
                )}
              </div>
            )}
            <div ref={finRef} />
          </div>

          {/* Entrada */}
          <form
            onSubmit={(e: FormEvent) => {
              e.preventDefault();
              enviar(texto);
            }}
            className="border-t border-line bg-surface px-3 pb-2.5 pt-3"
          >
            <div className="flex items-center gap-2 rounded-full border border-line bg-paper py-1 pl-4 pr-1 transition-colors focus-within:border-gold">
              <input
                ref={entradaRef}
                value={texto}
                onChange={(e) => setTexto(e.target.value)}
                onKeyDown={alTeclear}
                maxLength={LARGO_MAXIMO}
                placeholder="Escribe tu pregunta..."
                className="min-w-0 flex-1 bg-transparent py-2 text-sm text-ink outline-none placeholder:text-ink-soft/70"
              />
              {texto.length > LARGO_MAXIMO - 80 && (
                <span className="text-[10px] tabular-nums text-ink-soft">{LARGO_MAXIMO - texto.length}</span>
              )}
              <button
                type="submit"
                disabled={enviando || !texto.trim()}
                aria-label="Enviar pregunta"
                className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-gold to-gold-deep text-ink-fixed shadow-sm transition-transform hover:scale-105 disabled:scale-100 disabled:opacity-40"
              >
                <PaperPlaneTilt className="h-4 w-4" weight="fill" />
              </button>
            </div>
            <p className="mt-2 text-center text-[10px] text-ink-soft/80">
              Asistente automático: no da asesoría jurídica sobre tus casos.
            </p>
          </form>
        </motion.div>
      )}
    </AnimatePresence>
  );

  return (
    <>
      <button
        type="button"
        onClick={() => setAbierto((v) => !v)}
        aria-label="Ayuda"
        aria-expanded={abierto}
        title="Ayuda: pregúntale al asistente"
        className={cn(
          "relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition-colors",
          variante === "oscura" ? "text-night-ink/80 hover:bg-white/10 hover:text-night-ink" : "text-ink/70 hover:bg-ink/5 hover:text-ink",
        )}
      >
        <Lifebuoy weight={abierto ? "fill" : "regular"} className="h-5 w-5" />
      </button>
      {montado ? createPortal(panel, document.body) : null}
    </>
  );
}
