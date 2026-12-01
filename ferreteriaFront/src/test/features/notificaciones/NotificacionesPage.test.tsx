import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import Swal from "sweetalert2";

import NotificacionesPage from "@/features/notificaciones/NotificacionesPage";
import * as apiNotif from "@/lib/api/notificaciones";
import type { Notificacion } from "@/lib/api/types";
import { marcarTodoLeido, rutaNotificacion } from "@/store/notificaciones";
import { renderConProviders } from "@/test/helpers/renderProveedores";

vi.mock("@/lib/api/notificaciones");
vi.mock("sweetalert2", () => ({
	default: { fire: vi.fn(), showLoading: vi.fn(), close: vi.fn() },
}));
vi.mock("@/store/notificaciones", () => ({
	marcarTodoLeido: vi.fn().mockResolvedValue(undefined),
	rutaNotificacion: vi.fn().mockReturnValue("/ventas"),
	useNotificacionesStore: (
		sel: (s: { marcarLeidaLocal: (id: number) => void }) => unknown,
	) => sel({ marcarLeidaLocal: vi.fn() }),
}));

const LEIDA: Notificacion = {
	bandejaId: 1,
	tipo: "VENTA_TICKET",
	titulo: "Venta V-1",
	detalle: "Cliente mostrador",
	refTipo: "VENTA",
	refId: 5,
	leidaEn: new Date().toISOString(),
	creadaEn: new Date().toISOString(),
};

const NO_LEIDA: Notificacion = {
	...LEIDA,
	bandejaId: 2,
	titulo: "Venta V-2",
	leidaEn: null,
};

function pagina(data: Notificacion[]) {
	return {
		success: true,
		data,
		meta: {
			page: 0,
			size: 20,
			totalElements: data.length,
			totalPages: 1,
		},
	};
}

beforeEach(() => {
	vi.clearAllMocks();
	vi.mocked(apiNotif.apiNotificaciones).mockResolvedValue(
		pagina([LEIDA, NO_LEIDA]),
	);
	vi.mocked(apiNotif.apiMarcarLeida).mockResolvedValue(LEIDA);
	vi.mocked(marcarTodoLeido).mockResolvedValue(undefined);
	vi.mocked(rutaNotificacion).mockReturnValue("/ventas");
});

describe("NotificacionesPage", () => {
	it("elimina las leídas tras confirmar", async () => {
		const user = userEvent.setup();
		vi.mocked(apiNotif.apiEliminarLeidas).mockResolvedValue(1);
		renderConProviders(<NotificacionesPage />);
		expect(await screen.findByText("Venta V-1")).toBeInTheDocument();
		await user.click(screen.getByRole("button", { name: "Eliminar leídas" }));
		expect(
			await screen.findByText("Eliminar avisos leídos"),
		).toBeInTheDocument();
		const confirmar = screen.getAllByRole("button", {
			name: "Eliminar leídas",
		});
		await user.click(confirmar[confirmar.length - 1]);
		expect(apiNotif.apiEliminarLeidas).toHaveBeenCalledTimes(1);
		await waitFor(() =>
			expect(
				vi.mocked(apiNotif.apiNotificaciones).mock.calls.length,
			).toBeGreaterThan(1),
		);
	});

	it("deshabilita eliminar cuando no hay leídas", async () => {
		vi.mocked(apiNotif.apiNotificaciones).mockResolvedValue(
			pagina([NO_LEIDA]),
		);
		renderConProviders(<NotificacionesPage />);
		expect(await screen.findByText("Venta V-2")).toBeInTheDocument();
		expect(
			screen.getByRole("button", { name: "Eliminar leídas" }),
		).toBeDisabled();
	});

	it("muestra estado vacío cuando no hay avisos", async () => {
		vi.mocked(apiNotif.apiNotificaciones).mockResolvedValue(pagina([]));
		renderConProviders(<NotificacionesPage />);
		expect(
			await screen.findByText("Sin avisos por ahora."),
		).toBeInTheDocument();
		expect(
			screen.getByRole("button", { name: "Eliminar leídas" }),
		).toBeDisabled();
	});

	it("marca todas como leídas al hacer clic", async () => {
		const user = userEvent.setup();
		renderConProviders(<NotificacionesPage />);
		expect(await screen.findByText("Venta V-1")).toBeInTheDocument();
		await user.click(
			screen.getByRole("button", { name: "Marcar todas como leídas" }),
		);
		await waitFor(() => expect(marcarTodoLeido).toHaveBeenCalledTimes(1));
		await waitFor(() =>
			expect(
				vi.mocked(apiNotif.apiNotificaciones).mock.calls.length,
			).toBeGreaterThan(1),
		);
	});

	it("al abrir un aviso marca leída y navega al origen", async () => {
		const user = userEvent.setup();
		renderConProviders(<NotificacionesPage />);
		await user.click(
			await screen.findByRole("button", { name: /Venta V-2/ }),
		);
		expect(apiNotif.apiMarcarLeida).toHaveBeenCalledWith(2);
		await waitFor(() =>
			expect(rutaNotificacion).toHaveBeenCalledWith({ refTipo: "VENTA" }),
		);
	});

	it("muestra toast de error cuando falla el listado", async () => {
		vi.mocked(apiNotif.apiNotificaciones).mockRejectedValue(
			new Error("red caída"),
		);
		renderConProviders(<NotificacionesPage />);
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining("Cargando avisos…"),
				}),
			),
		);
	});

	it("muestra toast de error cuando falla eliminar leídas", async () => {
		const user = userEvent.setup();
		vi.mocked(apiNotif.apiEliminarLeidas).mockRejectedValue(
			new Error("fallo"),
		);
		renderConProviders(<NotificacionesPage />);
		expect(await screen.findByText("Venta V-1")).toBeInTheDocument();
		await user.click(screen.getByRole("button", { name: "Eliminar leídas" }));
		const dialog = await screen.findByRole("dialog");
		const confirmar = within(dialog).getAllByRole("button", {
			name: "Eliminar leídas",
		});
		await user.click(confirmar[confirmar.length - 1]);
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining(
						"No se pudieron eliminar los avisos.",
					),
				}),
			),
		);
	});
});
