import { afterEach, describe, expect, it, vi } from "vitest";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import type { ReactNode } from "react";
import Swal from "sweetalert2";

import ReportesIndexPage from "@/features/reportes/ReportesIndexPage";
import { ToastProvider } from "@/components/ui/Toast";
import {
	apiEnviarResumenSemanalInforme,
	apiEstadoResumenSemanalInforme,
} from "@/lib/api/reportes";
import { useAuthStore } from "@/store/auth";

vi.mock("sweetalert2", () => ({
	default: { fire: vi.fn(), showLoading: vi.fn(), close: vi.fn() },
}));

vi.mock("@/lib/api/reportes", () => ({
	apiEnviarResumenSemanalInforme: vi.fn(),
	apiEstadoResumenSemanalInforme: vi.fn(),
}));

function renderPage() {
	const qc = new QueryClient({
		defaultOptions: { queries: { retry: false } },
	});
	const wrapper = ({ children }: { children: ReactNode }) => (
		<MemoryRouter>
			<QueryClientProvider client={qc}>
				<ToastProvider>{children}</ToastProvider>
			</QueryClientProvider>
		</MemoryRouter>
	);
	return render(<ReportesIndexPage />, { wrapper });
}

function comoAdmin() {
	useAuthStore.setState({
		autenticado: true,
		usuario: { roles: ["ADMINISTRADOR"] } as never,
	});
}

function comoSinRol() {
	useAuthStore.setState({ autenticado: false, usuario: null });
}

afterEach(() => {
	vi.clearAllMocks();
	comoSinRol();
});

describe("ReportesIndexPage (smoke)", () => {
	it("renderiza título y todas las entradas de reportes", () => {
		renderPage();
		expect(screen.getByRole("heading", { name: "Reportes" })).toBeInTheDocument();
		for (const nombre of [
			"Ventas totales",
			"Análisis de compras",
			"Horas pico",
			"Mejores días",
			"Top productos",
			"Mejores clientes",
			"Mejores vendedores",
			"Cierre diario",
			"Mejores Categorías",
			"Inventario sin movimiento",
			"Panel de control",
		]) {
			expect(screen.getByText(nombre)).toBeInTheDocument();
		}
	});

	it("cada entrada enlaza a su ruta", () => {
		renderPage();
		expect(screen.getByRole("link", { name: /ventas totales/i })).toHaveAttribute(
			"href",
			"/reportes/ventas-totales",
		);
		expect(screen.getByRole("link", { name: /cierre diario/i })).toHaveAttribute(
			"href",
			"/reportes/cierre-diario",
		);
		expect(
			screen.getByRole("link", { name: /panel de control/i }),
		).toHaveAttribute("href", "/dashboard");
	});

	it("todas las entradas enlazan a su ruta correspondiente", () => {
		renderPage();
		const rutas: Array<[RegExp, string]> = [
			[/análisis de compras/i, "/reportes/analisis-compras"],
			[/horas pico/i, "/reportes/horas-pico"],
			[/mejores días/i, "/reportes/mejores-dias"],
			[/top productos/i, "/reportes/top-productos"],
			[/mejores clientes/i, "/reportes/mejores-clientes"],
			[/mejores vendedores/i, "/reportes/mejores-vendedores"],
			[/mejores categorías/i, "/reportes/mejores-categorias"],
			[/inventario sin movimiento/i, "/reportes/productos-sin-movimiento"],
		];
		for (const [nombre, href] of rutas) {
			expect(screen.getByRole("link", { name: nombre })).toHaveAttribute(
				"href",
				href,
			);
		}
		expect(screen.getAllByRole("link")).toHaveLength(11);
	});
});

describe("ReportesIndexPage (resumen semanal)", () => {
	it("oculta la tarjeta de resumen sin rol GERENTE/ADMINISTRADOR", () => {
		comoSinRol();
		renderPage();
		expect(screen.getByRole("heading", { name: "Reportes" })).toBeInTheDocument();
		expect(
			screen.queryByRole("button", { name: /enviar resumen/i }),
		).not.toBeInTheDocument();
		expect(
			screen.queryByText("Resumen semanal comercial"),
		).not.toBeInTheDocument();
	});

	it("muestra la tarjeta y envía directo cuando aún no se envió", async () => {
		const user = userEvent.setup();
		comoAdmin();
		vi.mocked(apiEstadoResumenSemanalInforme).mockResolvedValueOnce({
			inicio: "2026-09-28",
			fin: "2026-10-04",
			yaEnviado: false,
			estado: null,
			enviadoEn: null,
		});
		vi.mocked(apiEnviarResumenSemanalInforme).mockResolvedValueOnce({
			inicio: "2026-09-28",
			fin: "2026-10-04",
			destinatarios: 2,
			emailsEnviados: 2,
			whatsappsEnviados: 1,
			ventas: 50000,
			topProductos: 10,
			mejoresVendedores: 5,
		});
		renderPage();
		expect(
			screen.getByRole("button", { name: /enviar resumen/i }),
		).toBeInTheDocument();
		await user.click(screen.getByRole("button", { name: /enviar resumen/i }));
		await waitFor(() => {
			expect(apiEstadoResumenSemanalInforme).toHaveBeenCalledOnce();
			expect(apiEnviarResumenSemanalInforme).toHaveBeenCalledOnce();
		});
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining(
						"Resumen semanal enviado a 2 destinatarios",
					),
				}),
			),
		);
	});

	it("avisa si ya se envió y reenvía solo al confirmar", async () => {
		const user = userEvent.setup();
		comoAdmin();
		vi.mocked(apiEstadoResumenSemanalInforme).mockResolvedValueOnce({
			inicio: "2026-09-28",
			fin: "2026-10-04",
			yaEnviado: true,
			estado: "ENVIADA",
			enviadoEn: "2026-10-02T18:00:00Z",
		});
		vi.mocked(apiEnviarResumenSemanalInforme).mockResolvedValueOnce({
			inicio: "2026-09-28",
			fin: "2026-10-04",
			destinatarios: 1,
			emailsEnviados: 1,
			whatsappsEnviados: 0,
			ventas: 1000,
			topProductos: 3,
			mejoresVendedores: 2,
		});
		renderPage();
		await user.click(screen.getByRole("button", { name: /enviar resumen/i }));
		expect(await screen.findByText("Resumen ya enviado")).toBeInTheDocument();
		expect(apiEnviarResumenSemanalInforme).not.toHaveBeenCalled();
		await user.click(
			screen.getByRole("button", { name: /sí, reenviar/i }),
		);
		await waitFor(() =>
			expect(apiEnviarResumenSemanalInforme).toHaveBeenCalledOnce(),
		);
	});
});
