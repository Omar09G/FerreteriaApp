import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";

import GoogleCallback from "@/features/auth/GoogleCallback";
import http, { mensajeError } from "@/lib/api/client";
import { useAuthStore } from "@/store/auth";
import type { OtpChallenge } from "@/lib/api/types";

vi.mock("@/lib/api/client", () => ({
	default: { get: vi.fn() },
	mensajeError: vi.fn((e: unknown) =>
		e instanceof Error ? e.message : String(e),
	),
}));

const httpGet = vi.mocked(http.get);

const CHALLENGE: OtpChallenge = {
	challengeId: "ch-google-1",
	canales: ["email"],
	emailEnmascarado: "ad***@x",
	whatsappEnmascarado: null,
	expiraEnSegundos: 300,
} as OtpChallenge;

function renderPage(query: string) {
	return render(
		<MemoryRouter initialEntries={[`/auth/google${query}`]}>
			<Routes>
				<Route path="/auth/google" element={<GoogleCallback />} />
				<Route path="/auth/otp" element={<div>Pantalla OTP</div>} />
				<Route path="/login" element={<div>Ingreso</div>} />
			</Routes>
		</MemoryRouter>,
	);
}

beforeEach(() => {
	vi.clearAllMocks();
	localStorage.clear();
	sessionStorage.clear();
	useAuthStore.setState({
		autenticado: false,
		usuario: null,
		challenge: null,
		lastActivityAt: 0,
	});
});

describe("GoogleCallback", () => {
	it("recupera el desafío y navega al OTP con challengeId", async () => {
		httpGet.mockResolvedValue({ data: { success: true, data: CHALLENGE } });
		renderPage("?challengeId=ch-google-1");
		expect(await screen.findByText("Pantalla OTP")).toBeInTheDocument();
		expect(httpGet).toHaveBeenCalledWith("/auth/otp/desafio", {
			params: { challengeId: "ch-google-1" },
		});
		expect(useAuthStore.getState().challenge?.challengeId).toBe("ch-google-1");
	});

	it("con ?error= muestra el aviso y el enlace al login sin llamar al backend", () => {
		renderPage("?error=access_denied");
		expect(
			screen.getByText(
				"No fue posible iniciar sesión con Google. Intenta de nuevo.",
			),
		).toBeInTheDocument();
		expect(
			screen.getByRole("link", { name: "Volver al inicio de sesión" }),
		).toHaveAttribute("href", "/login");
		expect(httpGet).not.toHaveBeenCalled();
	});

	it("muestra el mensaje de error cuando falla la recuperación del desafío", async () => {
		httpGet.mockRejectedValueOnce(new Error("Desafío expirado"));
		renderPage("?challengeId=ch-viejo");
		expect(await screen.findByText("Desafío expirado")).toBeInTheDocument();
		expect(mensajeError).toHaveBeenCalled();
		expect(useAuthStore.getState().challenge).toBeNull();
		expect(
			screen.queryByRole("link", { name: "Volver al inicio de sesión" }),
		).toBeInTheDocument();
	});

	it("sin parámetros muestra el estado inicial sin navegar", async () => {
		renderPage("");
		expect(screen.getByText("Abriendo Google…")).toBeInTheDocument();
		expect(httpGet).not.toHaveBeenCalled();
		expect(
			screen.queryByText("Pantalla OTP"),
		).not.toBeInTheDocument();
	});
});
