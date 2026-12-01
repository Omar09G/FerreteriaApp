import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import Swal from "sweetalert2";

import ChatPage from "@/features/chat/ChatPage";
import * as apiChat from "@/lib/api/chat";
import * as apiAdmin from "@/lib/api/admin";
import type { ChatConversacion, ChatMensaje, Usuario } from "@/lib/api/types";
import { renderConProviders } from "@/test/helpers/renderProveedores";

vi.mock("@/lib/api/chat");
vi.mock("sweetalert2", () => ({
	default: { fire: vi.fn(), showLoading: vi.fn(), close: vi.fn() },
}));
vi.mock("@/lib/api/admin", () => ({
	apiUsuarios: vi.fn(),
}));

const CONV: ChatConversacion = {
	conversacionId: 1,
	tipo: "DIRECTA",
	titulo: "cajero",
	participantes: [
		{ usuarioId: 1, username: "gerente" },
		{ usuarioId: 2, username: "cajero" },
	],
	ultimoMensaje: {
		cuerpo: "Hola",
		autorNombre: "cajero",
		creadaEn: new Date().toISOString(),
	},
	noLeidos: 1,
};

const GRUPO: ChatConversacion = {
	conversacionId: 9,
	tipo: "GRUPO",
	titulo: "Almacén",
	participantes: [{ usuarioId: 1, username: "gerente" }],
	ultimoMensaje: null,
	noLeidos: 0,
};

const CONTACTO: Usuario = {
	usuarioId: 2,
	username: "cajero",
	roles: ["VENDEDOR"],
} as Usuario;

function pageUsuarios(data: Usuario[]) {
	return {
		success: true,
		data,
		meta: { page: 0, size: 50, totalElements: data.length, totalPages: 1 },
	};
}

function pageMensajes(data: ChatMensaje[]) {
	return {
		success: true,
		data,
		meta: { page: 0, size: 30, totalElements: data.length, totalPages: 1 },
	};
}

beforeEach(() => {
	vi.clearAllMocks();
	vi.mocked(apiChat.apiConversaciones).mockResolvedValue([CONV]);
	vi.mocked(apiChat.apiHistorial).mockResolvedValue(pageMensajes([]));
	vi.mocked(apiChat.apiMarcarChatLeida).mockResolvedValue(undefined);
	vi.mocked(apiAdmin.apiUsuarios).mockResolvedValue(pageUsuarios([CONTACTO]));
});

describe("ChatPage", () => {
	it("lista conversaciones y abre el hilo al hacer clic", async () => {
		const user = userEvent.setup();
		renderConProviders(<ChatPage />);
		expect(await screen.findByText("cajero")).toBeInTheDocument();
		await user.click(screen.getByRole("button", { name: /cajero/ }));
		expect(apiChat.apiHistorial).toHaveBeenCalledWith(1, {
			page: 0,
			size: 30,
		});
		expect(apiChat.apiMarcarChatLeida).toHaveBeenCalledWith(1);
	});

	it("envía con Enter y limpia el campo", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiEnviarMensaje).mockResolvedValue({
			mensajeId: 9,
			autorId: 1,
			autorNombre: "gerente",
			cuerpo: "Hola",
			creadaEn: new Date().toISOString(),
		});
		renderConProviders(<ChatPage />);
		await user.click(await screen.findByRole("button", { name: /cajero/ }));
		const campo = await screen.findByPlaceholderText("Escribe un mensaje…");
		await user.type(campo, "Hola{enter}");
		expect(apiChat.apiEnviarMensaje).toHaveBeenCalledWith(1, { cuerpo: "Hola" });
		await waitFor(() => expect(campo).toHaveValue(""));
	});

	it("elimina la conversación activa tras confirmar", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiSalirConversacion).mockResolvedValue(undefined);
		renderConProviders(<ChatPage />);
		await user.click(await screen.findByRole("button", { name: /cajero/ }));
		await user.click(await screen.findByRole("button", { name: "Eliminar chat" }));
		expect(await screen.findByText("Eliminar conversación")).toBeInTheDocument();
		const confirmar = screen.getAllByRole("button", { name: "Eliminar chat" });
		await user.click(confirmar[confirmar.length - 1]);
		expect(apiChat.apiSalirConversacion).toHaveBeenCalledWith(1);
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining("Conversación eliminada."),
				}),
			),
		);
	});

	it("muestra estados vacíos de lista y panel sin selección", async () => {
		vi.mocked(apiChat.apiConversaciones).mockResolvedValue([]);
		renderConProviders(<ChatPage />);
		expect(
			await screen.findByText(
				"Aún no tienes conversaciones. Busca un contacto para empezar.",
			),
		).toBeInTheDocument();
		expect(
			screen.getByText("Elige una conversación para ver los mensajes."),
		).toBeInTheDocument();
	});

	it("abre una directa desde la búsqueda de contactos", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiCrearDirecta).mockResolvedValue(CONV);
		renderConProviders(<ChatPage />);
		await user.type(
			await screen.findByPlaceholderText("Escribe un nombre de usuario…"),
			"caj",
		);
		await user.click(
			await screen.findByRole("button", { name: "cajero" }),
		);
		await waitFor(() =>
			expect(apiChat.apiCrearDirecta).toHaveBeenCalledWith({
				otroUsuarioId: 2,
			}),
		);
		expect(
			await screen.findByRole("button", { name: "Eliminar chat" }),
		).toBeInTheDocument();
	});

	it("muestra sin coincidencias cuando el contacto no existe", async () => {
		const user = userEvent.setup();
		renderConProviders(<ChatPage />);
		await user.type(
			await screen.findByPlaceholderText("Escribe un nombre de usuario…"),
			"nadie",
		);
		expect(await screen.findByText("Sin coincidencias.")).toBeInTheDocument();
	});

	it("crea un grupo con título y miembros seleccionados", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiCrearGrupo).mockResolvedValue(GRUPO);
		renderConProviders(<ChatPage />);
		await user.click(
			await screen.findByRole("button", { name: "Nuevo grupo" }),
		);
		expect(await screen.findByText("Nombre del grupo")).toBeInTheDocument();
		await user.type(
			screen.getByLabelText("Nombre del grupo"),
			"Almacén",
		);
		const miembros = screen.getByLabelText("Miembros");
		await user.selectOptions(miembros, "2");
		const crear = screen.getByRole("button", { name: "Crear grupo" });
		expect(crear).toBeEnabled();
		await user.click(crear);
		await waitFor(() =>
			expect(apiChat.apiCrearGrupo).toHaveBeenCalledWith({
				titulo: "Almacén",
				miembroIds: [2],
			}),
		);
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining("Grupo creado."),
				}),
			),
		);
	});

	it("deshabilita crear grupo sin título o miembros", async () => {
		const user = userEvent.setup();
		renderConProviders(<ChatPage />);
		await user.click(
			await screen.findByRole("button", { name: "Nuevo grupo" }),
		);
		const crear = await screen.findByRole("button", { name: "Crear grupo" });
		expect(crear).toBeDisabled();
		await user.type(screen.getByLabelText("Nombre del grupo"), "Ops");
		expect(crear).toBeDisabled();
		await user.selectOptions(screen.getByLabelText("Miembros"), "2");
		expect(crear).toBeEnabled();
	});

	it("muestra error y restaura el texto si el envío falla", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiEnviarMensaje).mockRejectedValue(
			new Error("caído"),
		);
		renderConProviders(<ChatPage />);
		await user.click(await screen.findByRole("button", { name: /cajero/ }));
		const campo = await screen.findByPlaceholderText("Escribe un mensaje…");
		await user.type(campo, "Hola{enter}");
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining(
						"No se pudo enviar el mensaje.",
					),
				}),
			),
		);
		expect(campo).toHaveValue("Hola");
	});

	it("muestra error si crear directa falla", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiCrearDirecta).mockRejectedValue(
			new Error("caído"),
		);
		renderConProviders(<ChatPage />);
		await user.type(
			await screen.findByPlaceholderText("Escribe un nombre de usuario…"),
			"caj",
		);
		await user.click(screen.getByRole("button", { name: "cajero" }));
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining(
						"No se pudo abrir la conversación.",
					),
				}),
			),
		);
	});

	it("cierra el hilo activo sin eliminarlo", async () => {
		const user = userEvent.setup();
		renderConProviders(<ChatPage />);
		await user.click(await screen.findByRole("button", { name: /cajero/ }));
		await user.click(await screen.findByRole("button", { name: "Cerrar" }));
		expect(
			await screen.findByText("Elige una conversación para ver los mensajes."),
		).toBeInTheDocument();
		expect(apiChat.apiSalirConversacion).not.toHaveBeenCalled();
	});

	it("muestra error si eliminar falla", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiSalirConversacion).mockRejectedValue(
			new Error("caído"),
		);
		renderConProviders(<ChatPage />);
		await user.click(await screen.findByRole("button", { name: /cajero/ }));
		await user.click(await screen.findByRole("button", { name: "Eliminar chat" }));
		const dialog = await screen.findByRole("dialog");
		const confirmar = within(dialog).getAllByRole("button", {
			name: "Eliminar chat",
		});
		await user.click(confirmar[confirmar.length - 1]);
		await waitFor(() =>
			expect(vi.mocked(Swal.fire)).toHaveBeenCalledWith(
				expect.objectContaining({
					text: expect.stringContaining(
						"No se pudo eliminar la conversación.",
					),
				}),
			),
		);
	});

	it("pinta mensajes propios y ajenos en el hilo", async () => {
		const user = userEvent.setup();
		vi.mocked(apiChat.apiHistorial).mockResolvedValue(
			pageMensajes([
				{
					mensajeId: 1,
					autorId: 1,
					autorNombre: "gerente",
					cuerpo: "yo escribí esto",
					creadaEn: new Date().toISOString(),
				},
				{
					mensajeId: 2,
					autorId: 2,
					autorNombre: "cajero",
					cuerpo: "respuesta del cajero",
					creadaEn: new Date().toISOString(),
				},
			]),
		);
		renderConProviders(<ChatPage />);
		await user.click(await screen.findByRole("button", { name: /cajero/ }));
		expect(await screen.findByText("yo escribí esto")).toBeInTheDocument();
		expect(screen.getByText("respuesta del cajero")).toBeInTheDocument();
		expect(screen.getAllByText("cajero").length).toBeGreaterThanOrEqual(3);
	});
});
