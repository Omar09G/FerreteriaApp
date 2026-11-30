import { useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import {
  AlertTriangle,
  Banknote,
  Boxes,
  ClipboardList,
  Minus,
  ReceiptText,
  Send,
  ShoppingBag,
  Store,
  TrendingDown,
  TrendingUp,
  Undo2,
} from "lucide-react";
import { Link } from "react-router-dom";
import { motion, useReducedMotion, useSpring, useTransform } from "motion/react";

import type { ReactNode } from "react";
import { useDocumentTitle } from "@/hooks/useDocumentTitle";
import { rangoFechas, type RangoFechas } from "@/lib/rango";
import { formatoFechaHora, formatoMoneda, hoyLocal } from "@/lib/format";
import {
  apiDashboard,
  apiEnviarInforme,
  apiInformeEstado,
  apiNarrativa,
} from "@/lib/api/reportes";
import { esApiError } from "@/lib/api/client";
import { Button } from "@/components/ui/Button";
import { Card } from "@/components/ui/Card";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Spinner } from "@/components/ui/Spinner";
import { useTieneRol } from "@/store/auth";
import { useT } from "@/i18n";
import type { InformeEstado, Narrativa } from "@/lib/api/types";

import { useToast } from "@/components/ui/Toast";

function fraseNarrativa(
  t: (clave: string, vars?: Record<string, string | number>) => string,
  n: Narrativa,
): { icono: "up" | "down" | "flat"; lineas: string[] } {
  const lineas: string[] = [];
  let icono: "up" | "down" | "flat" = "flat";
  if (n.ticketsHoy === 0) {
    lineas.push(t("dashboard.narrativa.sinVentas"));
  } else if (n.cambioPct === null) {
    lineas.push(t("dashboard.narrativa.sinAyer"));
  } else if (n.cambioPct > 0) {
    icono = "up";
    lineas.push(
      t("dashboard.narrativa.masQueAyer", { pct: String(n.cambioPct) }),
    );
  } else if (n.cambioPct < 0) {
    icono = "down";
    lineas.push(
      t("dashboard.narrativa.menosQueAyer", { pct: String(Math.abs(n.cambioPct)) }),
    );
  } else {
    lineas.push(t("dashboard.narrativa.igualQueAyer"));
  }
  if (n.productoEstrella) {
    lineas.push(
      t("dashboard.narrativa.estrella", {
        producto: n.productoEstrella,
        ingreso: formatoMoneda(n.estrellaIngreso ?? 0),
      }),
    );
  }
  return { icono, lineas };
}

/**
 * Número que cuenta hacia arriba con spring. Respeta reduced-motion
 * (salta al valor final) y usa tabular-nums del padre para no brincar.
 */
function ContadorAnimado({
  valor,
  formato,
}: {
  valor: number;
  formato: (n: number) => string;
}) {
  const reducido = useReducedMotion();
  const spring = useSpring(0, { stiffness: 80, damping: 20 });
  useEffect(() => {
    spring.set(valor);
  }, [valor, spring]);
  const texto = useTransform(spring, (v) => formato(v));
  if (reducido) return <>{formato(valor)}</>;
  return <motion.span>{texto}</motion.span>;
}

function KPI({
  icono,
  label,
  valor,
  alerta,
  indice = 0,
  numerico,
}: {
  icono: ReactNode;
  label: string;
  valor: string;
  alerta?: "warn" | "danger";
  /** Posición en la cuadrícula para entrada escalonada. */
  indice?: number;
  /** Si se indica, el valor cuenta hacia arriba en vez de aparecer fijo. */
  numerico?: { valor: number; formato: (n: number) => string };
}) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 12 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ delay: indice * 0.05, duration: 0.3 }}
    >
    <Card className="p-5">
      <div className="flex items-center gap-3">
        <span
          className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${
            alerta === "danger"
              ? "bg-red-100 text-red-600 dark:bg-red-950/40 dark:text-red-400"
              : alerta === "warn"
                ? "bg-amber-100 text-amber-600 dark:bg-amber-950/40 dark:text-amber-400"
                : "bg-warmbg text-primary"
          }`}
          aria-hidden
        >
          {icono}
        </span>
        <div className="min-w-0">
          <p className="text-xs uppercase tracking-wide text-muted">{label}</p>
          <p className="truncate text-lg font-bold tabular-nums text-ink">
            {numerico ? (
              <ContadorAnimado valor={numerico.valor} formato={numerico.formato} />
            ) : (
              valor
            )}
          </p>
        </div>
      </div>
    </Card>
    </motion.div>
  );
}

export default function DashboardPage() {
  useDocumentTitle("Inicio");
  const t = useT();
  const { success: mostrarExito, error: mostrarError, loading: mostrarCarga } = useToast();
  const [rango] = useState<RangoFechas>(() => rangoFechas());
  const puedeEnviar = useTieneRol(["ADMINISTRADOR", "GERENTE"]);
  const [enviando, setEnviando] = useState(false);
  const [confirmarReenvio, setConfirmarReenvio] = useState<InformeEstado | null>(null);

  const { data, isLoading, error } = useQuery({
    queryKey: ["dashboard", rango.inicio, rango.fin],
    queryFn: () => apiDashboard(rango.inicio, rango.fin),
  });

  // Narrativa solo cuando el rango es hoy (banner "hoy vs ayer + estrella").
  const esHoy = rango.inicio === rango.fin && rango.fin === hoyLocal();
  const narrativa = useQuery({
    queryKey: ["narrativa"],
    queryFn: apiNarrativa,
    enabled: esHoy,
    staleTime: 60_000,
  });
  const relato =
    esHoy && narrativa.data ? fraseNarrativa(t, narrativa.data) : null;

  useEffect(() => {
    if (error)
      mostrarError(
        esApiError(error) ? error.mensajeParaUsuario() : String(error),
      );
  }, [error, mostrarError]);

  async function enviarInforme() {
    if (enviando) return;
    const cerrarCarga = mostrarCarga("Verificando informe…");
    try {
      const estado = await apiInformeEstado(rango.inicio, rango.fin);
      if (estado.yaEnviado) {
        setConfirmarReenvio(estado);
        return;
      }
      await ejecutarEnvio();
    } catch (e) {
      mostrarError(esApiError(e) ? e.mensajeParaUsuario() : String(e));
    } finally {
      cerrarCarga();
    }
  }

  async function ejecutarEnvio() {
    if (enviando) return;
    setEnviando(true);
    const cerrarCarga = mostrarCarga("Enviando informe…");
    try {
      const r = await apiEnviarInforme(rango.inicio, rango.fin);
      setConfirmarReenvio(null);
      mostrarExito(
        `Informe enviado a ${r.destinatarios} destinatarios (${r.emailsEnviados} correos, ${r.whatsappEnviados} WhatsApp).`,
      );
    } catch (e) {
      mostrarError(esApiError(e) ? e.mensajeParaUsuario() : String(e));
    } finally {
      cerrarCarga();
      setEnviando(false);
    }
  }

  return (
    <div className="space-y-6">
      <header className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-ink">Panel de control</h1>
          <p className="text-sm text-muted">
            Resumen del periodo seleccionado.
          </p>
        </div>
        {puedeEnviar && (
          <Button
            variant="primary"
            size="sm"
            disabled={enviando}
            onClick={enviarInforme}
          >
            <Send className="h-4 w-4" aria-hidden />
            {enviando ? "Enviando…" : "Enviar informe"}
          </Button>
        )}
      </header>

      {isLoading && <Spinner label="Cargando indicadores…" />}

      {relato && (
        <Card
          className="border-l-4 border-l-primary"
          role="status"
          aria-live="polite"
        >
          <div className="flex items-start gap-3">
            <span
              className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${
                relato.icono === "down"
                  ? "bg-red-100 text-red-700 dark:bg-red-950/40 dark:text-red-400"
                  : relato.icono === "up"
                    ? "bg-green-100 text-green-700 dark:bg-green-950/40 dark:text-green-400"
                    : "bg-warmbg text-primary"
              }`}
              aria-hidden
            >
              {relato.icono === "down" ? (
                <TrendingDown className="h-5 w-5" />
              ) : relato.icono === "up" ? (
                <TrendingUp className="h-5 w-5" />
              ) : (
                <Minus className="h-5 w-5" />
              )}
            </span>
            <div className="min-w-0 space-y-1">
              {relato.lineas.map((linea) => (
                <p key={linea} className="text-sm font-medium text-ink">
                  {linea}
                </p>
              ))}
            </div>
          </div>
        </Card>
      )}

      {data && (
        <>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <KPI
              icono={<TrendingUp className="h-5 w-5" />}
              label="Ventas en rango"
              valor={formatoMoneda(data.ventasEnRango)}
              indice={0}
              numerico={{ valor: data.ventasEnRango, formato: formatoMoneda }}
            />
            <KPI
              icono={<ReceiptText className="h-5 w-5" />}
              label="Tickets"
              valor={String(data.ticketsEnRango)}
              indice={1}
              numerico={{
                valor: data.ticketsEnRango,
                formato: (n) => String(Math.round(n)),
              }}
            />
            <KPI
              icono={<Undo2 className="h-5 w-5" />}
              label="Devoluciones"
              valor={`${data.devolucionesEnRango} · ${formatoMoneda(data.totalDevueltoEnRango)}`}
              alerta={data.devolucionesEnRango > 0 ? "warn" : undefined}
              indice={2}
            />
            <KPI
              icono={<ShoppingBag className="h-5 w-5" />}
              label="Ticket promedio"
              valor={formatoMoneda(data.ticketPromedioEnRango)}
              indice={3}
              numerico={{ valor: data.ticketPromedioEnRango, formato: formatoMoneda }}
            />
            <KPI
              icono={<Banknote className="h-5 w-5" />}
              label="Saldo por cobrar"
              valor={formatoMoneda(data.saldoPorCobrar)}
              alerta={data.saldoPorCobrar > 0 ? "warn" : undefined}
              indice={4}
              numerico={{ valor: data.saldoPorCobrar, formato: formatoMoneda }}
            />
            <KPI
              icono={<AlertTriangle className="h-5 w-5" />}
              label="Cobranza vencida"
              valor={formatoMoneda(data.cobranzaVencida)}
              alerta={data.cobranzaVencida > 0 ? "danger" : undefined}
              indice={5}
              numerico={{ valor: data.cobranzaVencida, formato: formatoMoneda }}
            />
            <KPI
              icono={<Boxes className="h-5 w-5" />}
              label="Valor de inventario"
              valor={formatoMoneda(data.valorInventario)}
              indice={6}
              numerico={{ valor: data.valorInventario, formato: formatoMoneda }}
            />
            {data.productosAgotados > 0 ? (
              <Link to="/inventario/stock?soloBajoStock=1" className="block">
                <KPI
                  icono={<ClipboardList className="h-5 w-5" />}
                  label="Productos agotados"
                  valor={String(data.productosAgotados)}
                  alerta="danger"
                  indice={7}
                  numerico={{
                    valor: data.productosAgotados,
                    formato: (n) => String(Math.round(n)),
                  }}
                />
              </Link>
            ) : (
              <KPI
                icono={<ClipboardList className="h-5 w-5" />}
                label="Productos agotados"
                valor="0"
                indice={7}
              />
            )}
            {data.productosBajoStock > 0 ? (
              <Link to="/inventario/stock?soloBajoStock=1" className="block">
                <KPI
                  icono={<AlertTriangle className="h-5 w-5" />}
                  label="Productos bajo mínimo"
                  valor={String(data.productosBajoStock)}
                  alerta="warn"
                  indice={8}
                  numerico={{
                    valor: data.productosBajoStock,
                    formato: (n) => String(Math.round(n)),
                  }}
                />
              </Link>
            ) : (
              <KPI
                icono={<AlertTriangle className="h-5 w-5" />}
                label="Productos bajo mínimo"
                valor="0"
                indice={8}
              />
            )}
            <KPI
              icono={<TrendingUp className="h-5 w-5" />}
              label="Promociones activas"
              valor={String(data.promocionesActivas)}
              indice={9}
              numerico={{
                valor: data.promocionesActivas,
                formato: (n) => String(Math.round(n)),
              }}
            />
            <KPI
              icono={<Store className="h-5 w-5" />}
              label="Cajas abiertas"
              valor={String(data.cajasAbiertas)}
              indice={10}
              numerico={{
                valor: data.cajasAbiertas,
                formato: (n) => String(Math.round(n)),
              }}
            />
          </div>

          <Card
            titulo={`Periodo seleccionado`}
            actions={
              <Link
                to="/reportes"
                className="text-sm text-primary hover:underline"
              >
                Ver reportes →
              </Link>
            }
          >
            <p className="text-sm text-muted">
              Consulta ventas, compras, clientes, vendedores e inventario en la
              sección Reportes, con el mismo rango de fechas.
            </p>
          </Card>
        </>
      )}

      <ConfirmDialog
        open={confirmarReenvio !== null}
        title="Informe ya enviado"
        confirmLabel="Sí, reenviar"
        tone="primary"
        busy={enviando}
        onCancel={() => !enviando && setConfirmarReenvio(null)}
        onConfirm={ejecutarEnvio}
      >
        <p className="text-sm text-ink">
          El informe del periodo seleccionado ya se envió
          {confirmarReenvio?.enviadoEn
            ? ` el ${formatoFechaHora(confirmarReenvio.enviadoEn)}`
            : ""}
          . ¿Desea enviarlo nuevamente por correo y WhatsApp?
        </p>
      </ConfirmDialog>
    </div>
  );
}
