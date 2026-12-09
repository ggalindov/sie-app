"use client";

import { useEffect, useState, type FormEvent } from "react";
import { toast } from "sonner";
import { CheckCircle, UploadSimple } from "@phosphor-icons/react";
import {
  cambiarContrasena,
  consultarMiFirma,
  subirMiFirma,
  obtenerImagenMiFirma,
  ajustarMiFirma,
  ApiError,
  type EstadoMiFirma,
} from "@/lib/admin-api";
import { useAuth } from "@/lib/auth-context";
import { AdminPageHeader, AdminCard, AdminButton } from "@/components/admin/ui";
import { PasswordInput } from "@/components/admin/password-input";
import { SignatureCanvas } from "@/components/firma/signature-canvas";

export default function PerfilPage() {
  const { sesion } = useAuth();
  const [contrasenaActual, setContrasenaActual] = useState("");
  const [contrasenaNueva, setContrasenaNueva] = useState("");
  const [confirmacion, setConfirmacion] = useState("");
  const [enviando, setEnviando] = useState(false);

  const [tieneFirma, setTieneFirma] = useState<boolean | null>(null);
  const [firmaPng, setFirmaPng] = useState<Blob | null>(null);
  const [subiendoFirma, setSubiendoFirma] = useState(false);
  const [estadoFirma, setEstadoFirma] = useState<EstadoMiFirma | null>(null);
  // Cambia cada vez que se guarda o ajusta la firma, para volver a pedir la imagen.
  const [versionFirma, setVersionFirma] = useState(0);

  useEffect(() => {
    consultarMiFirma()
      .then((r) => {
        setTieneFirma(r.tieneFirma);
        setEstadoFirma(r);
      })
      .catch(() => setTieneFirma(false));
  }, []);

  async function onSubirFirmaDibujada() {
    if (!firmaPng) {
      toast.error("Dibuja tu firma antes de guardar.");
      return;
    }
    setSubiendoFirma(true);
    try {
      await subirMiFirma(new File([firmaPng], "firma.png", { type: "image/png" }));
      toast.success("Firma guardada. El motor de firma la usará automáticamente en tus documentos pendientes.");
      setTieneFirma(true);
      setVersionFirma((v) => v + 1);
      consultarMiFirma().then(setEstadoFirma).catch(() => undefined);
      setFirmaPng(null);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo guardar la firma.");
    } finally {
      setSubiendoFirma(false);
    }
  }

  async function onSubirFirmaArchivo(archivo: File) {
    setSubiendoFirma(true);
    try {
      await subirMiFirma(archivo);
      toast.success("Firma guardada. El motor de firma la usará automáticamente en tus documentos pendientes.");
      setTieneFirma(true);
      setVersionFirma((v) => v + 1);
      consultarMiFirma().then(setEstadoFirma).catch(() => undefined);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo guardar la firma.");
    } finally {
      setSubiendoFirma(false);
    }
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (contrasenaNueva.length < 8) {
      toast.error("La nueva contraseña debe tener al menos 8 caracteres.");
      return;
    }
    if (contrasenaNueva !== confirmacion) {
      toast.error("Las contraseñas no coinciden.");
      return;
    }
    setEnviando(true);
    try {
      await cambiarContrasena(contrasenaActual, contrasenaNueva);
      toast.success("Contraseña actualizada.");
      setContrasenaActual("");
      setContrasenaNueva("");
      setConfirmacion("");
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo cambiar la contraseña.");
    } finally {
      setEnviando(false);
    }
  }

  return (
    <div className="max-w-lg">
      <AdminPageHeader title="Mi perfil" />

      <AdminCard>
        <p className="text-sm font-medium text-ink">{sesion?.nombre}</p>
        <p className="text-sm text-ink-soft">{sesion?.correo}</p>
        <p className="mt-1 text-xs text-ink-soft">
          {sesion?.rol === "ADMIN_GENERAL" ? "Administrador General" : "Abogado"}
        </p>
      </AdminCard>

      <AdminCard className="mt-6">
        <div className="flex items-center justify-between">
          <h2 className="font-display text-lg text-ink">Mi firma</h2>
          {tieneFirma && (
            <span className="inline-flex items-center gap-1.5 text-xs font-medium text-emerald-700">
              <CheckCircle className="h-4 w-4" weight="fill" /> Guardada
            </span>
          )}
        </div>
        <p className="mt-1 text-xs text-ink-soft">
          El motor de firma electrónica usa esta imagen para insertar tu firma automáticamente en los documentos donde
          quedes como firmante de staff. Dibújala abajo o sube una imagen (PNG/JPEG, máx. 10MB).
        </p>

        {tieneFirma === null ? null : (
          <div className="mt-4 space-y-3">
            {tieneFirma && estadoFirma && (
              <FirmaGuardada
                estado={estadoFirma}
                version={versionFirma}
                onAjustada={() => {
                  setVersionFirma((v) => v + 1);
                  consultarMiFirma().then(setEstadoFirma).catch(() => undefined);
                }}
              />
            )}
            <p className="text-xs font-medium text-ink-soft">
              {tieneFirma ? "Reemplazar por una nueva firma" : "Dibuja tu firma"}
            </p>
            <SignatureCanvas onCambio={(png) => setFirmaPng(png)} />
            <div className="flex flex-wrap items-center gap-3">
              <AdminButton onClick={onSubirFirmaDibujada} disabled={subiendoFirma || !firmaPng}>
                {subiendoFirma ? "Guardando..." : "Guardar firma dibujada"}
              </AdminButton>
              <label className="inline-flex cursor-pointer items-center gap-1.5 text-xs font-medium text-ink-soft hover:text-ink">
                <UploadSimple className="h-3.5 w-3.5" weight="light" /> O sube una imagen
                <input
                  type="file"
                  accept="image/png,image/jpeg"
                  className="hidden"
                  onChange={(e) => {
                    const archivo = e.target.files?.[0];
                    if (archivo) onSubirFirmaArchivo(archivo);
                  }}
                />
              </label>
            </div>
          </div>
        )}
      </AdminCard>

      <AdminCard className="mt-6">
        <h2 className="font-display text-lg text-ink">Cambiar contraseña</h2>
        <form onSubmit={onSubmit} className="mt-5 space-y-4">
          <div className="space-y-2">
            <label htmlFor="actual" className="text-sm font-medium text-ink">
              Contraseña actual
            </label>
            <PasswordInput
              id="actual"
              required
              value={contrasenaActual}
              onChange={(e) => setContrasenaActual(e.target.value)}
              className="w-full rounded-xl border border-line bg-paper px-4 py-3 text-sm text-ink focus:border-gold-deep focus:outline-none"
            />
          </div>
          <div className="space-y-2">
            <label htmlFor="nueva" className="text-sm font-medium text-ink">
              Nueva contraseña
            </label>
            <PasswordInput
              id="nueva"
              required
              value={contrasenaNueva}
              onChange={(e) => setContrasenaNueva(e.target.value)}
              className="w-full rounded-xl border border-line bg-paper px-4 py-3 text-sm text-ink focus:border-gold-deep focus:outline-none"
            />
          </div>
          <div className="space-y-2">
            <label htmlFor="confirmar" className="text-sm font-medium text-ink">
              Confirmar nueva contraseña
            </label>
            <PasswordInput
              id="confirmar"
              required
              value={confirmacion}
              onChange={(e) => setConfirmacion(e.target.value)}
              className="w-full rounded-xl border border-line bg-paper px-4 py-3 text-sm text-ink focus:border-gold-deep focus:outline-none"
            />
          </div>
          <AdminButton type="submit" disabled={enviando}>
            {enviando ? "Guardando..." : "Actualizar contraseña"}
          </AdminButton>
        </form>
      </AdminCard>
    </div>
  );
}

// Muestra la firma que quedó guardada y deja ajustar su tamaño con vista previa en vivo.
// 100% = el trazo llena el marco con su margen estándar; el servidor no deja pasar del
// máximo para que el trazo nunca se corte.
function FirmaGuardada({ estado, version, onAjustada }: { estado: EstadoMiFirma; version: number; onAjustada: () => void }) {
  const [url, setUrl] = useState<string | null>(null);
  const [error, setError] = useState(false);
  const [zoom, setZoom] = useState(estado.zoom);
  const [guardando, setGuardando] = useState(false);

  useEffect(() => {
    let cancelado = false;
    let creada: string | null = null;
    obtenerImagenMiFirma()
      .then((u) => {
        if (cancelado) URL.revokeObjectURL(u);
        else {
          creada = u;
          setUrl(u);
          setError(false);
        }
      })
      .catch(() => !cancelado && setError(true));
    return () => {
      cancelado = true;
      if (creada) URL.revokeObjectURL(creada);
    };
  }, [version]);

  useEffect(() => setZoom(estado.zoom), [estado.zoom]);

  const cambio = Math.abs(zoom - estado.zoom) > 0.005;

  async function guardar() {
    setGuardando(true);
    try {
      await ajustarMiFirma(Number(zoom.toFixed(2)));
      toast.success("Tamaño de la firma ajustado.");
      onAjustada();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo ajustar la firma.");
    } finally {
      setGuardando(false);
    }
  }

  return (
    <div className="rounded-xl border border-line bg-surface p-4">
      <p className="text-xs font-medium text-ink-soft">Tu firma guardada</p>
      <div
        className="relative mt-2 w-full max-w-md overflow-hidden rounded-lg border border-line bg-white"
        style={{ aspectRatio: "640 / 240" }}
      >
        {url ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={url}
            alt="Firma guardada"
            className="absolute inset-0 h-full w-full object-contain transition-transform duration-150"
            style={{ transform: `scale(${zoom / estado.zoom})` }}
          />
        ) : (
          <p className="absolute inset-0 flex items-center justify-center text-xs text-ink-soft">
            {error ? "No se pudo cargar la firma." : "Cargando firma..."}
          </p>
        )}
      </div>
      <div className="mt-3 flex max-w-md items-center gap-3">
        <label htmlFor="tamano-firma" className="text-xs font-medium text-ink">
          Tamaño
        </label>
        <input
          id="tamano-firma"
          type="range"
          min={estado.zoomMinimo}
          max={estado.zoomMaximo}
          step={0.05}
          value={zoom}
          onChange={(e) => setZoom(Number(e.target.value))}
          className="flex-1 accent-[var(--color-gold-deep)]"
        />
        <span className="w-12 text-right text-xs tabular-nums text-ink-soft">{Math.round(zoom * 100)}%</span>
      </div>
      <div className="mt-3 flex flex-wrap items-center gap-3">
        <AdminButton onClick={guardar} disabled={guardando || !cambio}>
          {guardando ? "Guardando..." : "Guardar tamaño"}
        </AdminButton>
        {cambio && (
          <button type="button" onClick={() => setZoom(estado.zoom)} className="text-xs font-medium text-ink-soft hover:text-ink">
            Deshacer
          </button>
        )}
      </div>
    </div>
  );
}
