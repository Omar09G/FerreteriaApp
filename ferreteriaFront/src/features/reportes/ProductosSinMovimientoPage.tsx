import { useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import CardListReportes from "./CardListReportes";
import { esApiError } from "@/lib/api/client";
import { useToast } from "@/components/ui/Toast";
import { useDocumentTitle } from "@/hooks/useDocumentTitle";
import { ChartSkeleton } from "@/components/ui/Skeleton";
import { Card } from "@/components/ui/Card";
import { DataTable, type Columna } from "@/components/ui/DataTable";
import { ExportarExcel } from "@/components/ui/ExportarExcel";
import { EmptyState } from "@/components/ui/EmptyState";
import { formatoMoneda, formatoNumero } from "@/lib/format";
import { apiProductosSinMovimiento } from "@/lib/api/reportes";
import type { ProductosSinMovimiento } from "@/lib/api/types";
import { Badge } from "@/components/ui/Badge";
import { ReporteHeader } from "./ReporteHeader";

export default function ProductosSinMovimientoPage() {
	useDocumentTitle("Productos sin movimiento");
	const { error: mostrarError } = useToast();

	const { data, isLoading, error } = useQuery({
		queryKey: ["productos-sin-movimiento"],
		queryFn: () => apiProductosSinMovimiento(),
	});

	useEffect(() => {
		if (error)
			mostrarError(
				esApiError(error) ? error.mensajeParaUsuario() : String(error),
			);
	}, [error, mostrarError]);

	const columnas: Columna<ProductosSinMovimiento>[] = [
		{
			key: "productoId",
			header: "ID",
			exportar: (v) => v.productoId,
			render: (v) => v.productoId,
		},
		{
			key: "codigo",
			header: "Código",
			exportar: (v) => v.codigo,
			render: (v) => v.codigo,
		},
		{
			key: "producto",
			header: "Producto",
			exportar: (v) => v.producto,
			render: (v) => v.producto,
		},
		{
			key: "categoria",
			header: "Categoría",
			exportar: (v) => v.categoria,
			render: (v) => v.categoria,
		},
		{
			key: "stock",
			header: "Stock",
			align: "right",
			exportar: (v) => formatoNumero(v.stock),
			render: (v) => <Badge tone="default">{formatoNumero(v.stock)}</Badge>,
		},
		{
			key: "costoActual",
			header: "Costo actual",
			align: "right",
			exportar: (v) => formatoMoneda(v.costoActual),
			render: (v) => formatoMoneda(v.costoActual),
		},
		{
			key: "dineroDetenidoEnEstante",
			header: "Dinero en estante",
			align: "right",
			exportar: (v) => formatoMoneda(v.dineroDetenidoEnEstante),
			render: (v) => (
				<Badge tone="info">{formatoMoneda(v.dineroDetenidoEnEstante)}</Badge>
			),
		},
		{
			key: "ultimaVenta",
			header: "Última venta",
			exportar: (v) => v.ultimaVenta,
			render: (v) => v.ultimaVenta,
		},
		{
			key: "diasSinVender",
			header: "Días sin vender",
			align: "right",
			exportar: (v) => formatoNumero(v.diasSinVender),
			render: (v) => (
				<Badge tone="warning">{formatoNumero(v.diasSinVender)}</Badge>
			),
		},
		{
			key: "prioridadPromocion",
			header: "Prioridad promoción",
			exportar: (v) => v.prioridadPromocion,
			render: (v) => <Badge tone="danger">{v.prioridadPromocion}</Badge>,
		},
	];

	return (
		<div className="space-y-4">
			<ReporteHeader
				titulo="Productos sin movimiento"
				subtitulo="Productos sin venta en los últimos 60 días, con capital detenido y prioridad de promoción."
			/>
			{isLoading && <ChartSkeleton />}
			{data && data.length > 0 && (
				<Card
					titulo="Productos sin movimiento"
					actions={
						<ExportarExcel columnas={columnas} items={data} archivo="sin-movimiento" />
					}
				>
					<DataTable
						columnas={columnas}
						items={data}
						caption="Productos sin movimiento"
						rowKey={(v) => v.productoId}
					/>
				</Card>
			)}
			{data && data.length === 0 && (
				<EmptyState
					title="No hay productos sin venta en 60 días"
					descripcion="El inventario activo registró ventas durante los últimos 60 días."
				/>
			)}
			<CardListReportes />
		</div>
	);
}
