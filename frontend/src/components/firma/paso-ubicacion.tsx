"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { ArrowClockwise, ArrowRight, Copy, MapPin } from "@phosphor-icons/react";
import { toast } from "sonner";
import { plataforma, esNavegadorEmbebido } from "@/lib/firma/navegador";
import { ApiError } from "@/lib/firma-publica-api";

export type Coordenadas = { lat: number; lon: number; precisionM: number };

type Fallo = "denegado" | "no_disponible" | "tiempo" | "sin_soporte" | "guardado";

const MENSAJES: Record<Fallo, string> = {
  denegado: "El permiso de ubicación está bloqueado para este sitio. Actívalo con estos pasos y toca «Reintentar ubicación».",
  no_disponible: "Tu celular no pudo calcular la ubicación. Revisa que el GPS o «Ubicación» esté encendido e inténtalo de nuevo.",
  tiempo: "La ubicación está tardando demasiado. Acércate a una ventana o sal a un lugar abierto y vuelve a intentarlo.",
  sin_soporte: "Este navegador no permite compartir la ubicación. Abre el enlace en Chrome o Safari.",
  guardado: "Obtuvimos tu ubicación pero no se pudo guardar. Revisa tu internet y reintenta.",
};

function pasosParaActivar(): string[] {
  switch (plataforma()) {
    case "ios":
      return [
        "Abre Ajustes del iPhone, entra a «Privacidad y seguridad» y luego a «Localización». Debe estar activada.",
        "En esa misma lista busca tu navegador (Safari o Chrome) y elige «Al usar la app».",
        "En Safari toca «aA» junto a la dirección, entra a «Configuración del sitio web» y en Ubicación elige «Permitir».",
        "Vuelve aquí y toca «Reintentar ubicación». Si no aparece el aviso, recarga la página.",
      ];
    case "android":
      return [
        "Baja la barra superior del celular y enciende «Ubicación».",
        "En Chrome toca el candado o los controles que están junto a la dirección, entra a «Permisos» y activa «Ubicación».",
        "Si no ves esa opción: Ajustes del celular, Aplicaciones, tu navegador, Permisos, Ubicación, «Permitir».",
        "Vuelve aquí y toca «Reintentar ubicación». Si no aparece el aviso, recarga la página.",
      ];
    default:
      return ["Permite la ubicación para este sitio en la configuración de tu navegador y vuelve a intentarlo."];
  }
}

// Paso obligatorio de ubicación. Dos límites del navegador que explican el diseño:
// 1. El aviso de permiso solo aparece de forma confiable si la petición nace de un toque.
// 2. Si la persona ya lo bloqueó, NINGÚN botón puede volver a mostrar el aviso: toca explicarle
//    cómo desbloquearlo. Por eso el reintento viene acompañado de los pasos.
export function PasoUbicacion({
  onUbicacion,
  onDenegado,
}: {
  onUbicacion: (coordenadas: Coordenadas) => Promise<void>;
  onDenegado: () => void;
}) {
  const [buscando, setBuscando] = useState(false);
  const [fallo, setFallo] = useState<Fallo | null>(null);
  // Motivo que devolvió el servidor al guardar (enlace vencido, demasiados intentos...).
  const [motivoGuardado, setMotivoGuardado] = useState<string | null>(null);
  const intentoRef = useRef(0);
  const vigilanteRef = useRef<number | null>(null);
  // El padre recrea estas funciones en cada render; se guardan en refs para no reiniciar efectos.
  const onUbicacionRef = useRef(onUbicacion);
  const onDenegadoRef = useRef(onDenegado);

  useEffect(() => {
    onUbicacionRef.current = onUbicacion;
    onDenegadoRef.current = onDenegado;
  });

  const limpiarVigilante = useCallback(() => {
    if (vigilanteRef.current !== null) window.clearTimeout(vigilanteRef.current);
    vigilanteRef.current = null;
  }, []);

  const solicitar = useCallback(() => {
    if (!navigator.geolocation) {
      setFallo("sin_soporte");
      return;
    }
    const intento = ++intentoRef.current;
    setBuscando(true);
    setFallo(null);
    limpiarVigilante();
    // Algunos navegadores dentro de otras apps nunca responden: sin esto el botón queda colgado.
    vigilanteRef.current = window.setTimeout(() => {
      if (intento !== intentoRef.current) return;
      setBuscando(false);
      setFallo("tiempo");
    }, 45_000);

    const exito = (pos: GeolocationPosition) => {
      if (intento !== intentoRef.current) return;
      limpiarVigilante();
      setFallo(null);
      setBuscando(true);
      onUbicacionRef
        .current({ lat: pos.coords.latitude, lon: pos.coords.longitude, precisionM: pos.coords.accuracy })
        .catch((err) => {
          setMotivoGuardado(err instanceof ApiError ? err.message : null);
          setFallo("guardado");
        })
        .finally(() => setBuscando(false));
    };

    const terminarConError = (error: GeolocationPositionError) => {
      limpiarVigilante();
      setBuscando(false);
      if (error.code === error.PERMISSION_DENIED) {
        setFallo("denegado");
        onDenegadoRef.current();
      } else {
        setFallo(error.code === error.TIMEOUT ? "tiempo" : "no_disponible");
      }
    };

    navigator.geolocation.getCurrentPosition(
      exito,
      (error) => {
        if (intento !== intentoRef.current) return;
        if (error.code === error.PERMISSION_DENIED) {
          terminarConError(error);
          return;
        }
        // Sin señal GPS (bajo techo): segundo intento con ubicación por red, mucho más rápida.
        navigator.geolocation.getCurrentPosition(
          exito,
          (segundo) => {
            if (intento === intentoRef.current) terminarConError(segundo);
          },
          { enableHighAccuracy: false, timeout: 20_000, maximumAge: 300_000 },
        );
      },
      { enableHighAccuracy: true, timeout: 15_000, maximumAge: 60_000 },
    );
  }, [limpiarVigilante]);

  // Si la persona activa el permiso desde los ajustes sin recargar, se continúa solo.
  useEffect(() => {
    let estado: PermissionStatus | null = null;
    let vigente = true;
    navigator.permissions
      ?.query({ name: "geolocation" })
      .then((resultado) => {
        if (!vigente) return;
        estado = resultado;
        if (resultado.state === "denied") setFallo("denegado");
        resultado.onchange = () => {
          if (resultado.state === "granted") solicitar();
        };
      })
      .catch(() => undefined);
    return () => {
      vigente = false;
      if (estado) estado.onchange = null;
      intentoRef.current++;
      limpiarVigilante();
    };
  }, [solicitar, limpiarVigilante]);

  async function copiarEnlace() {
    try {
      await navigator.clipboard.writeText(window.location.href);
      toast.success("Enlace copiado. Pégalo en Chrome o Safari.");
    } catch {
      toast.error("No se pudo copiar. Mantén presionada la barra de direcciones para copiarlo.");
    }
  }

  return (
    <div>
      <h2 className="font-display text-lg text-[#1a1a1a]">Confirma tu ubicación</h2>
      <p className="mt-2 text-sm text-[#6b6b6b]">
        Al tocar el botón, tu celular te preguntará si permites compartir la ubicación: elige «Permitir». Es un
        requisito de este proceso de firma.
      </p>

      {esNavegadorEmbebido() && (
        <p className="mt-3 rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-900">
          Parece que abriste el enlace dentro de otra aplicación. Si no aparece el aviso, ábrelo en Chrome o Safari.
        </p>
      )}

      {fallo && (
        <div role="alert" className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-800">
          <p>{(fallo === "guardado" && motivoGuardado) || MENSAJES[fallo]}</p>
          {fallo === "denegado" && (
            <ol className="mt-2 list-decimal space-y-1 pl-5 text-xs">
              {pasosParaActivar().map((paso) => (
                <li key={paso}>{paso}</li>
              ))}
            </ol>
          )}
        </div>
      )}

      <button
        type="button"
        onClick={solicitar}
        disabled={buscando}
        className="mt-5 flex w-full items-center justify-center gap-2 rounded-lg bg-[#b5922e] px-4 py-3 text-sm font-semibold text-[#1a1a1a] transition-opacity disabled:opacity-60"
      >
        {fallo ? <ArrowClockwise className="h-4 w-4" weight="bold" /> : <MapPin className="h-4 w-4" weight="bold" />}
        {buscando ? "Buscando tu ubicación..." : fallo ? "Reintentar ubicación" : "Compartir mi ubicación"}
        {!buscando && !fallo && <ArrowRight className="h-4 w-4" weight="bold" />}
      </button>

      {fallo && (
        <div className="mt-3 flex gap-2">
          <button
            type="button"
            onClick={() => window.location.reload()}
            className="flex-1 rounded-lg bg-[#1a1a1a]/5 px-3 py-2.5 text-xs font-medium text-[#1a1a1a]"
          >
            Recargar la página
          </button>
          <button
            type="button"
            onClick={copiarEnlace}
            className="flex flex-1 items-center justify-center gap-1.5 rounded-lg bg-[#1a1a1a]/5 px-3 py-2.5 text-xs font-medium text-[#1a1a1a]"
          >
            <Copy className="h-3.5 w-3.5" weight="bold" /> Copiar enlace
          </button>
        </div>
      )}
    </div>
  );
}
