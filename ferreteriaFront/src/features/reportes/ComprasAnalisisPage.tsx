import { useEffect, useState } from "react";
import {
	Area,
	AreaChart,
	CartesianGrid,
	ResponsiveContainer,
	Tooltip,
	XAxis,
	YAxis,
} from "recharts";

import { Card } from "@/components/ui/Card";
import { DataTable, type Columna } from "@/components/ui/DataTable";
import { EmptyState } from "@/components/ui/EmptyState";
import { ExportarExcel } from "@/components/ui/ExportarExcel";
import { ChartSkeleton } from "@/components/ui/Skeleton";
import { useToast } from "@/components/ui/Toast";
import { useDocumentTitle } from "@/hooks/useDocumentTitle";
import { useReporte } from "@/hooks/useReporte";
import { apiAnalisisCompras } from "@/lib/api/compras";
import { esApiError } from "@/lib/api/client";
import type { CompraAnalisisDia, CompraAnalisisProveedor } from "@/lib/api/types";
import { formatoFecha, formatoMoneda, formatoNumero } from "@/lib/format";
import { rangoFechas, type RangoFechas } from "@/lib/rango";

import CardListReportes from "./CardListReportes";
import { ReporteHeader } from "./ReporteHeader";

export default function ComprasAnalisisPage() {
	useDocumentTitle("Análisis de compras");
	const { error: mostrarError } = useToast();
	const [rango, setRango] = useState<RangoFechas>(() => rangoFechas());
	const { data, isLoading, error } = useReporte(
		"analisis-compras",
		apiAnalisisCompras,
		rango,
	);

	useEffect(() => {
		if (error)
			mostrarError(
				esApiError(error) ? error.mensajeParaUsuario() : String(error),
			);
	}, [error, mostrarError]);

	const columnasDias: Columna<CompraAnalisisDia>[] = [
		{
			key: "fecha",
			header: "Fecha",
			exportar: (v) => formatoFecha(v.fecha),
			render: (v) => formatoFecha(v.fecha),
		},
		{
			key: "numCompras",
			header: "Compras recibidas",
			align: "right",
			exportar: (v) => formatoNumero(v.numCompras),
			render: (v) => formatoNumero(v.numCompras),
		},
		{
			key: "totalComprado",
			header: "Total comprado",
			align: "right",
			exportar: (v) => formatoMoneda(v.totalComprado),
			render: (v) => formatoMoneda(v.totalComprado),
		},
		{
			key: "totalDevuelto",
			header: "Devoluciones",
			align: "right",
			exportar: (v) => formatoMoneda(v.totalDevuelto),
			render: (v) => formatoMoneda(v.totalDevuelto),
		},
		{
			key: "netoComprado",
			header: "Neto comprado",
			align: "right",
			exportar: (v) => formatoMoneda(v.netoComprado),
			render: (v) => formatoMoneda(v.netoComprado),
		},
	];

	const columnasProveedores: Columna<CompraAnalisisProveedor>[] = [
		{
			key: "proveedor",
			header: "Proveedor",
			exportar: (v) => v.proveedor,
			render: (v) => v.proveedor,
		},
		{
			key: "numCompras",
			header: "Compras",
			align: "right",
			exportar: (v) => formatoNumero(v.numCompras),
			render: (v) => formatoNumero(v.numCompras),
		},
		{
			key: "totalComprado",
			header: "Total comprado",
			align: "right",
			exportar: (v) => formatoMoneda(v.totalComprado),
			render: (v) => formatoMoneda(v.totalComprado),
		},
		{
			key: "totalDevuelto",
			header: "Devoluciones",
			align: "right",
			exportar: (v) => formatoMoneda(v.totalDevuelto),
			render: (v) => formatoMoneda(v.totalDevuelto),
		},
		{
			key: "netoComprado",
			header: "Neto comprado",
			align: "right",
			exportar: (v) => formatoMoneda(v.netoComprado),
			render: (v) => formatoMoneda(v.netoComprado),
		},
		{
			key: "ticketPromedio",
			header: "Promedio por compra",
			align: "right",
			exportar: (v) => formatoMoneda(v.ticketPromedio),
			render: (v) => formatoMoneda(v.ticketPromedio),
		},
	];

	const tieneActividad = Boolean(
		data &&
		(data.comprasPorDia.length > 0 || data.numCompras > 0 || data.totalDevuelto > 0),
	);

	return (
		<div className="space-y-4">
			<ReporteHeader
				titulo="Análisis de compras"
				subtitulo="Compras recibidas, devoluciones y proveedores del periodo."
				rango={rango}
				onChange={setRango}
			/>
			{isLoading && <ChartSkeleton />}
			{data && tieneActividad && (
				<>
					<div className="grid grid-cols-2 gap-3 lg:grid-cols-3">
						<Card titulo="Compras recibidas">
							<p className="text-2xl font-bold text-ink">
								{formatoNumero(data.numCompras)}
							</p>
						</Card>
						<Card titulo="Proveedores">
							<p className="text-2xl font-bold text-ink">
								{formatoNumero(data.numProveedores)}
							</p>
						</Card>
						<Card titulo="Ticket promedio">
							<p className="text-2xl font-bold text-ink">
								{formatoMoneda(data.ticketPromedio)}
							</p>
						</Card>
						<Card titulo="Total comprado">
							<p className="text-2xl font-bold text-ink">
								{formatoMoneda(data.totalComprado)}
							</p>
						</Card>
						<Card titulo="Devoluciones">
							<p className="text-2xl font-bold text-ink">
								{formatoMoneda(data.totalDevuelto)}
							</p>
						</Card>
						<Card titulo="Neto comprado">
							<p className="text-2xl font-bold text-primary">
								{formatoMoneda(data.netoComprado)}
							</p>
						</Card>
					</div>

					{data.comprasPorDia.length > 0 && (
						<Card titulo="Compras y devoluciones por día">
							<ResponsiveContainer width="100%" height={280}>
								<AreaChart data={data.comprasPorDia} margin={{ left: 8, right: 8 }}>
									<CartesianGrid strokeDasharray="3 3" stroke="var(--color-line)" />
									<XAxis
										dataKey="fecha"
										tickFormatter={formatoFecha}
										stroke="var(--color-muted)"
										fontSize={12}
									/>
									<YAxis
										stroke="var(--color-muted)"
										fontSize={12}
										tickFormatter={(value: number) => formatoMoneda(value)}
										width={90}
									/>
									<Tooltip
										formatter={(value, name) => [
											formatoMoneda(Number(value)),
											String(name),
										]}
										labelFormatter={(label) => formatoFecha(String(label))}
									/>
									<Area
										type="monotone"
										dataKey="totalComprado"
										stroke="var(--color-chart-1)"
										fill="var(--color-chart-1)"
										fillOpacity={0.14}
										name="Total comprado"
									/>
									<Area
										type="monotone"
										dataKey="totalDevuelto"
										stroke="var(--color-chart-2)"
										fill="var(--color-chart-2)"
										fillOpacity={0.14}
										name="Devoluciones"
									/>
									<Area
										type="monotone"
										dataKey="netoComprado"
										stroke="var(--color-chart-3)"
										fill="var(--color-chart-3)"
										fillOpacity={0.14}
										name="Neto comprado"
									/>
								</AreaChart>
							</ResponsiveContainer>
						</Card>
					)}

					{data.comprasPorDia.length > 0 && (
						<Card
							titulo="Detalle por día"
							actions={
								<ExportarExcel
									columnas={columnasDias}
									items={data.comprasPorDia}
									archivo="analisis-compras-diario"
								/>
							}
						>
							<DataTable
								columnas={columnasDias}
								items={data.comprasPorDia}
									rowKey={(row) => row.fecha}
									caption="Compras recibidas y devoluciones por día"
							/>
						</Card>
					)}

					{data.principalesProveedores.length > 0 && (
						<Card
							titulo="Proveedores principales"
							actions={
								<ExportarExcel
									columnas={columnasProveedores}
									items={data.principalesProveedores}
									archivo="analisis-compras-proveedores"
								/>
							}
						>
							<DataTable
								columnas={columnasProveedores}
								items={data.principalesProveedores}
								rowKey={(row) => row.proveedorId}
								caption="Proveedores con más compras recibidas"
							/>
						</Card>
					)}
				</>
			)}
			{data && !tieneActividad && !isLoading && (
				<EmptyState
					title="Sin compras en el periodo"
					descripcion="Ajusta el rango de fechas para consultar compras recibidas y devoluciones."
				/>
			)}
			<CardListReportes />
		</div>
	);
}