import { afterEach, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import type { ReactNode } from "react";

import ComprasAnalisisPage from "@/features/reportes/ComprasAnalisisPage";
import { ToastProvider } from "@/components/ui/Toast";
import { apiAnalisisCompras } from "@/lib/api/compras";
import type { CompraAnalisis } from "@/lib/api/types";

const analisis: CompraAnalisis = {
	fechaInicio: "2026-11-01",
	fechaFin: "2026-11-30",
	numCompras: 2,
	numProveedores: 1,
	totalComprado: 200,
	totalDevuelto: 20,
	netoComprado: 180,
	ticketPromedio: 100,
	comprasPorDia: [
		{
			fecha: "2026-11-10",
			numCompras: 2,
			totalComprado: 200,
			totalDevuelto: 20,
			netoComprado: 180,
		},
	],
	principalesProveedores: [
		{
			proveedorId: 7,
			proveedor: "Proveedor ejemplo",
			numCompras: 2,
			totalComprado: 200,
			totalDevuelto: 20,
			netoComprado: 180,
			ticketPromedio: 100,
		},
	],
};

vi.mock("recharts", () => ({
	ResponsiveContainer: ({ children }: { children: React.ReactNode }) => (
		<>{children}</>
	),
	AreaChart: ({ children }: { children: React.ReactNode }) => <>{children}</>,
	Area: () => null,
	CartesianGrid: () => null,
	Tooltip: () => null,
	XAxis: () => null,
	YAxis: () => null,
}));

vi.mock("@/lib/api/compras", () => ({
	apiAnalisisCompras: vi.fn(async () => analisis),
}));

function renderPage() {
	const queryClient = new QueryClient({
		defaultOptions: { queries: { retry: false } },
	});
	const wrapper = ({ children }: { children: ReactNode }) => (
		<MemoryRouter>
			<QueryClientProvider client={queryClient}>
				<ToastProvider>{children}</ToastProvider>
			</QueryClientProvider>
		</MemoryRouter>
	);
	return render(<ComprasAnalisisPage />, { wrapper });
}

afterEach(() => {
	vi.clearAllMocks();
});

describe("ComprasAnalisisPage", () => {
	it("muestra indicadores, tendencia, detalle y proveedores", async () => {
		renderPage();

		expect(
			await screen.findByRole("heading", { name: "Análisis de compras" }),
		).toBeInTheDocument();
		expect(
			await screen.findByText("Compras y devoluciones por día"),
		).toBeInTheDocument();
		expect(screen.getByText("Detalle por día")).toBeInTheDocument();
		expect(screen.getByText("Proveedor ejemplo")).toBeInTheDocument();
		expect(screen.getAllByRole("button", { name: /excel/i })).toHaveLength(2);
	});

	it("muestra estado vacío cuando el periodo no tiene actividad", async () => {
		vi.mocked(apiAnalisisCompras).mockResolvedValueOnce({
			...analisis,
			numCompras: 0,
			numProveedores: 0,
			totalComprado: 0,
			totalDevuelto: 0,
			netoComprado: 0,
			ticketPromedio: 0,
			comprasPorDia: [],
			principalesProveedores: [],
		});

		renderPage();

		expect(await screen.findByText("Sin compras en el periodo")).toBeInTheDocument();
	});
});