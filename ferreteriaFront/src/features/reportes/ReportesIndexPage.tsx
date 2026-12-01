import { useState } from "react";
import { Link } from "react-router-dom";
import {
	CalendarClock,
	CircleDollarSign,
	Clock3,
	LayoutDashboard,
	Medal,
	Send,
	ShoppingCart,
	Truck,
	Users,
	UserCheck,
} from "lucide-react";

import { esApiError } from "@/lib/api/client";
import {
	apiEnviarResumenSemanalInforme,
	apiEstadoResumenSemanalInforme,
} from "@/lib/api/reportes";
import type { ResumenSemanalInformeEstado } from "@/lib/api/types";
import { formatoFechaHora } from "@/lib/format";
import { useDocumentTitle } from "@/hooks/useDocumentTitle";
import { Button } from "@/components/ui/Button";
import { Card } from "@/components/ui/Card";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { useToast } from "@/components/ui/Toast";
import { useTieneRol } from "@/store/auth";

const ENTRADAS = [
	{
		a: "/reportes/ventas-totales",
		etiqueta: "Ventas totales",
		descripcion: "Tendencia diaria, total e utilidad.",
		icono: <ShoppingCart className="h-5 w-5" />,
	},
	{
		a: "/reportes/horas-pico",
		etiqueta: "Horas pico",
		descripcion: "Horas de mayor actividad.",
		icono: <Clock3 className="h-5 w-5" />,
	},
	{
		a: "/reportes/analisis-compras",
		etiqueta: "Análisis de compras",
		descripcion: "Compras recibidas, devoluciones y proveedores principales.",
		icono: <Truck className="h-5 w-5" />,
	},
	{
		a: "/reportes/mejores-dias",
		etiqueta: "Mejores días",
		descripcion: "Días de la semana con más venta.",
		icono: <CalendarClock className="h-5 w-5" />,
	},
	{
		a: "/reportes/top-productos",
		etiqueta: "Top productos",
		descripcion: "Productos más vendidos y utilidad.",
		icono: <Medal className="h-5 w-5" />,
	},
	{
		a: "/reportes/mejores-clientes",
		etiqueta: "Mejores clientes",
		descripcion: "Clientes con mayor compra.",
		icono: <Users className="h-5 w-5" />,
	},
	{
		a: "/reportes/mejores-vendedores",
		etiqueta: "Mejores vendedores",
		descripcion: "Vendedores con mejor desempeño.",
		icono: <UserCheck className="h-5 w-5" />,
	},
	{
		a: "/reportes/cierre-diario",
		etiqueta: "Cierre diario",
		descripcion: "Cuadratura de cortes por día.",
		icono: <CircleDollarSign className="h-5 w-5" />,
	},
	{
		a: "/reportes/mejores-categorias",
		etiqueta: "Mejores Categorías",
		descripcion: "Categorías con mayor venta y utilidad.",
		icono: <Medal className="h-5 w-5" />,
	},
	{
		a: "/reportes/productos-sin-movimiento",
		etiqueta: "Inventario sin movimiento",
		descripcion: "Productos sin venta en los últimos 60 días.",
		icono: <ShoppingCart className="h-5 w-5" />,
	},
	{
		a: "/dashboard",
		etiqueta: "Panel de control",
		descripcion: "Indicadores clave del periodo.",
		icono: <LayoutDashboard className="h-5 w-5" />,
	},
];

export default function ReportesIndexPage() {
	useDocumentTitle("Reportes");
	const {
		error: mostrarError,
		success: mostrarExito,
		loading: mostrarCarga,
	} = useToast();
	const puedeEnviar = useTieneRol(["ADMINISTRADOR", "GERENTE"]);
	const [enviando, setEnviando] = useState(false);
	const [confirmarReenvio, setConfirmarReenvio] =
		useState<ResumenSemanalInformeEstado | null>(null);

	// Un solo toast de carga por flujo (ver StockPage).
	async function enviarResumen() {
		if (enviando) return;
		setEnviando(true);
		const cerrarCarga = mostrarCarga("Verificando resumen…");
		try {
			const estado = await apiEstadoResumenSemanalInforme();
			cerrarCarga();
			if (estado.yaEnviado) {
				setConfirmarReenvio(estado);
				return;
			}
			await ejecutarEnvio();
		} catch (e) {
			cerrarCarga();
			mostrarError(esApiError(e) ? e.mensajeParaUsuario() : String(e));
		} finally {
			setEnviando(false);
		}
	}

	async function ejecutarEnvio() {
		if (enviando) return;
		setEnviando(true);
		const cerrarCarga = mostrarCarga("Enviando resumen…");
		try {
			const r = await apiEnviarResumenSemanalInforme();
			setConfirmarReenvio(null);
			mostrarExito(
				`Resumen semanal enviado a ${r.destinatarios} destinatarios (${r.emailsEnviados} correos, ${r.whatsappsEnviados} WhatsApp): ${r.topProductos} productos, ${r.mejoresVendedores} vendedores.`,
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
			<header>
				<h1 className="text-xl font-bold text-ink">Reportes</h1>
				<p className="text-sm text-muted">
					Todos los reportes usan el rango de fechas (por defecto, hoy).
				</p>
			</header>
			<div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
				{ENTRADAS.map((e) => (
					<Link key={e.a} to={e.a} className="block">
						<Card className="h-full p-4 transition-colors hover:border-primary">
							<div className="flex items-start gap-3">
								<span
									className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-warmbg text-primary"
									aria-hidden
								>
									{e.icono}
								</span>
								<div>
									<p className="font-semibold text-ink">{e.etiqueta}</p>
									<p className="text-sm text-muted">{e.descripcion}</p>
								</div>
							</div>
						</Card>
					</Link>
				))}
			</div>
			{puedeEnviar && (
				<Card
					titulo="Resumen semanal comercial"
					actions={
						<Button
							variant="primary"
							size="sm"
							disabled={enviando}
							onClick={enviarResumen}
						>
							<Send className="h-4 w-4" aria-hidden />
							{enviando ? "Enviando…" : "Enviar resumen"}
						</Button>
					}
				>
					<p className="text-sm text-muted">
						Informe de la semana en curso (KPIs de ventas, top productos y
						mejores vendedores) por correo y WhatsApp a gerentes y
						administradores. Se envía solo los viernes a las 18:00.
					</p>
				</Card>
			)}
			<ConfirmDialog
				open={confirmarReenvio !== null}
				title="Resumen ya enviado"
				confirmLabel="Sí, reenviar"
				tone="primary"
				busy={enviando}
				onCancel={() => !enviando && setConfirmarReenvio(null)}
				onConfirm={ejecutarEnvio}
			>
				<p className="text-sm text-ink">
					El resumen semanal del {confirmarReenvio?.inicio ?? ""} al{" "}
					{confirmarReenvio?.fin ?? ""} ya se envió
					{confirmarReenvio?.enviadoEn
						? ` el ${formatoFechaHora(confirmarReenvio.enviadoEn)}`
						: ""}
					. ¿Desea enviarlo nuevamente por correo y WhatsApp?
				</p>
			</ConfirmDialog>
		</div>
	);
}
