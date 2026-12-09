"use client";

import Link from "next/link";
import { useEffect, useState, type MouseEvent } from "react";
import { toast } from "sonner";
import {
  textoConfirmarArchivar,
  textoConfirmarDesarchivar,
  resultadoArchivar,
  resultadoDesarchivar,
} from "@/lib/archivado-documento";
import { Plus, FileText, ShieldCheck, WarningCircle, Trash, Archive, ArrowUUpLeft } from "@phosphor-icons/react";
import {
  listarDocumentosFirma,
  eliminarDocumentoFirma,
  archivarDocumentoFirma,
  desarchivarDocumentoFirma,
  ApiError,
  type DocumentoFirmaListado,
  type EstadoDocumentoFirma,
} from "@/lib/admin-api";
import { AdminPageHeader, AdminButton, AdminCard, Badge, EmptyState, AdminLoader } from "@/components/admin/ui";
import { useAuth } from "@/lib/auth-context";

function formatearFecha(iso: string) {
  return new Date(iso).toLocaleDateString("es-CO", {
    day: "numeric",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    timeZone: "America/Bogota",
  });
}

const etiquetaEstado: Record<EstadoDocumentoFirma, string> = {
  DILIGENCIADO: "Diligenciado",
  EMITIDO: "Emitido (pendiente firma staff)",
  FIRMADO_STAFF: "Firmado por staff",
  NOTIFICADO: "Notificado a las partes",
  EN_FIRMA_PARTES: "En firma de partes",
  SELLADO: "Sellado",
  REMITIDO: "Remitido",
  ENCRIPTADO: "Completado",
  ANULADO: "Anulado",
  CANCELADO: "Cancelado",
};

function tonoEstado(estado: EstadoDocumentoFirma): "neutral" | "gold" | "success" | "warning" | "danger" {
  if (estado === "ANULADO" || estado === "CANCELADO") return "danger";
  if (estado === "ENCRIPTADO" || estado === "REMITIDO" || estado === "SELLADO") return "success";
  if (estado === "EN_FIRMA_PARTES" || estado === "NOTIFICADO") return "gold";
  if (estado === "EMITIDO") return "warning";
  return "neutral";
}

// Mismas dos condiciones que ya exige el backend (DocumentoAdminService.eliminar) y que
// repite la vista de detalle (ver [id]/page.tsx, ESTADOS_ELIMINABLES): solo se puede
// eliminar un documento que ya esté Cancelado o Anulado, nunca uno con firmantes activos.
const ESTADOS_ELIMINABLES = ["ANULADO", "CANCELADO"];
const filtros: { label: string; estado?: EstadoDocumentoFirma }[] = [
  { label: "Todos" },
  { label: "Pendientes de firma staff", estado: "EMITIDO" },
  { label: "En firma de partes", estado: "EN_FIRMA_PARTES" },
  { label: "Completados", estado: "ENCRIPTADO" },
  { label: "Anulados", estado: "ANULADO" },
  { label: "Cancelados", estado: "CANCELADO" },
];

export default function DocumentosPage() {
  const { sesion } = useAuth();
  const [documentos, setDocumentos] = useState<DocumentoFirmaListado[] | null>(null);
  const [filtroActivo, setFiltroActivo] = useState(0);
  const [eliminandoId, setEliminandoId] = useState<string | null>(null);
  const [verArchivados, setVerArchivados] = useState(false);
  const [archivandoId, setArchivandoId] = useState<string | null>(null);

  useEffect(() => {
    cargar(filtros[filtroActivo].estado);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [filtroActivo, verArchivados]);

  async function onArchivar(e: MouseEvent, d: DocumentoFirmaListado, archivar: boolean) {
    e.preventDefault();
    e.stopPropagation();
    const mensaje = archivar
      ? textoConfirmarArchivar(d.estadoDocumento, d.nombre)
      : textoConfirmarDesarchivar(d.estadoDocumento, d.nombre);
    if (!window.confirm(mensaje)) return;
    const id = d.id;
    setArchivandoId(id);
    try {
      await (archivar ? archivarDocumentoFirma(id) : desarchivarDocumentoFirma(id));
      const r = archivar ? resultadoArchivar(d.estadoDocumento) : resultadoDesarchivar(d.estadoDocumento);
      toast.success(r.titulo, { description: r.detalle });
      // Sale de la vista actual: en la principal si se archivó, en archivados si se desarchivó.
      setDocumentos((actual) => actual?.filter((d) => d.id !== id) ?? actual);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo completar la acción.");
    } finally {
      setArchivandoId(null);
    }
  }

  function cargar(estado?: EstadoDocumentoFirma) {
    setDocumentos(null);
    listarDocumentosFirma(estado, verArchivados)
      .then(setDocumentos)
      .catch(() => toast.error("No se pudieron cargar los documentos."));
  }

  // Mismo texto de confirmación que ya usa la vista de detalle ([id]/page.tsx, onEliminar)
  // -- un solo estilo de confirmación en todo el módulo, esto es solo un acceso rápido
  // desde el listado, no una acción distinta.
  async function onEliminar(e: MouseEvent, id: string) {
    e.preventDefault();
    e.stopPropagation();
    if (
      !window.confirm(
        "¿Eliminar este documento por completo del sistema? Esta acción no se puede deshacer -- se borran el archivo, los firmantes y toda la línea de tiempo.",
      )
    ) {
      return;
    }
    setEliminandoId(id);
    try {
      await eliminarDocumentoFirma(id);
      toast.success("Documento eliminado.");
      setDocumentos((actual) => actual?.filter((d) => d.id !== id) ?? actual);
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : "No se pudo eliminar el documento.");
    } finally {
      setEliminandoId(null);
    }
  }

  return (
    <div>
      <AdminPageHeader
        title="Documentos para firma"
        description="Sube un documento, asigna abogados y partes, y el motor de firma electrónica se encarga del resto."
        action={
          sesion?.rol === "ADMIN_GENERAL" ? (
            <Link href="/admin/documentos/nuevo">
              <AdminButton>
                <Plus className="h-4 w-4" weight="bold" />
                Nuevo documento
              </AdminButton>
            </Link>
          ) : undefined
        }
      />

      <div className="mb-5 flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={() => setVerArchivados((v) => !v)}
          aria-pressed={verArchivados}
          className={`mr-2 inline-flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-medium ring-1 transition-colors ${
            verArchivados ? "bg-gold text-ink-fixed ring-gold" : "bg-transparent text-ink-soft ring-line hover:bg-ink/5"
          }`}
        >
          <Archive className="h-3.5 w-3.5" weight="bold" />
          {verArchivados ? "Viendo archivados (volver)" : "Ver archivados"}
        </button>
        {filtros.map((f, i) => (
          <button
            key={f.label}
            type="button"
            onClick={() => setFiltroActivo(i)}
            className={`rounded-full px-3.5 py-1.5 text-xs font-medium transition-colors ${
              i === filtroActivo ? "bg-ink text-paper" : "bg-ink/5 text-ink-soft hover:bg-ink/10"
            }`}
          >
            {f.label}
          </button>
        ))}
      </div>

      {verArchivados && (
        <div className="mb-4 rounded-xl border border-gold/40 bg-gold-pale/30 px-4 py-3 text-xs leading-relaxed text-ink">
          <p className="font-semibold">Documentos archivados</p>
          <p className="mt-0.5 text-ink-soft">
            Mientras un documento esté archivado no se puede descargar ni abrir, ni desde el panel ni con los enlaces de las
            partes. Los procesos de firma que estaban en curso quedaron interrumpidos. Si desarchivas un documento, vuelve a
            estar disponible y, si estaba en proceso, la firma continúa.
          </p>
        </div>
      )}

      {documentos === null ? (
        <AdminLoader />
      ) : documentos.length === 0 ? (
        <EmptyState
          title={verArchivados ? "No hay documentos archivados en este filtro" : "No hay documentos en este filtro"}
          description={
            verArchivados
              ? "Los documentos terminados que archives aparecerán aquí."
              : sesion?.rol === "ADMIN_GENERAL"
                ? "Crea el primero desde el botón de arriba."
                : undefined
          }
        />
      ) : (
        <div className="space-y-3">
          {documentos.map((d) => (
            <Link key={d.id} href={`/admin/documentos/${d.id}`}>
              <AdminCard className="flex flex-col gap-3 transition-shadow hover:shadow-sm sm:flex-row sm:items-center sm:justify-between">
                <div className="flex min-w-0 items-start gap-3">
                  <span className="mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gold-pale/50 text-gold-deep">
                    <FileText className="h-4 w-4" weight="light" />
                  </span>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="font-medium text-ink">{d.nombre}</p>
                      <Badge tone={tonoEstado(d.estadoDocumento)}>{etiquetaEstado[d.estadoDocumento]}</Badge>
                      {d.estadoIntegridad === "ALTERADO" && (
                        <Badge tone="danger">
                          <WarningCircle className="h-3 w-3" weight="bold" /> Alterado
                        </Badge>
                      )}
                      {d.estadoIntegridad === "VIGENTE" && d.estadoDocumento !== "DILIGENCIADO" && (
                        <span className="inline-flex items-center gap-1 text-[11px] text-emerald-700">
                          <ShieldCheck className="h-3.5 w-3.5" weight="bold" /> Íntegro
                        </span>
                      )}
                    </div>
                    <p className="mt-1 text-xs text-ink-soft">
                      {d.numeroSecuencia ? `Nº ${d.numeroSecuencia} · ` : ""}
                      Subido por {d.creadoPorNombre ?? "—"} · {formatearFecha(d.fechaCreacion)}
                    </p>
                  </div>
                </div>
                {sesion?.rol === "ADMIN_GENERAL" && (
                  <button
                    type="button"
                    onClick={(e) => onArchivar(e, d, !verArchivados)}
                    disabled={archivandoId === d.id}
                    aria-label={verArchivados ? "Desarchivar documento" : "Archivar documento"}
                    title={verArchivados ? "Desarchivar" : "Archivar"}
                    className="flex h-8 w-8 shrink-0 items-center justify-center self-end rounded-lg text-ink-soft transition-colors hover:bg-ink/5 hover:text-ink disabled:opacity-40 sm:self-auto"
                  >
                    {verArchivados ? <ArrowUUpLeft className="h-4 w-4" weight="bold" /> : <Archive className="h-4 w-4" weight="light" />}
                  </button>
                )}
                {sesion?.rol === "ADMIN_GENERAL" && ESTADOS_ELIMINABLES.includes(d.estadoDocumento) && (
                  <button
                    type="button"
                    onClick={(e) => onEliminar(e, d.id)}
                    disabled={eliminandoId === d.id}
                    aria-label="Eliminar documento"
                    className="flex h-8 w-8 shrink-0 items-center justify-center self-end rounded-lg text-ink-soft transition-colors hover:bg-red-50 hover:text-red-700 disabled:opacity-40 sm:self-auto"
                  >
                    <Trash className="h-4 w-4" weight={eliminandoId === d.id ? "fill" : "light"} />
                  </button>
                )}
              </AdminCard>
            </Link>
          ))}
        </div>
      )}
    </div>
  );
}
