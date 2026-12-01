import { describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";

import CardListReportes from "@/features/reportes/CardListReportes";
import { ReporteHeader } from "@/features/reportes/ReporteHeader";
import type { RangoFechas } from "@/lib/rango";

const RANGO: RangoFechas = { inicio: "2026-11-01", fin: "2026-11-30" };

describe("CardListReportes", () => {
	it("enlaza a la sección de reportes con el texto de apoyo", () => {
		render(
			<MemoryRouter>
				<CardListReportes />
			</MemoryRouter>,
		);
		expect(screen.getByText("Periodo seleccionado")).toBeInTheDocument();
		expect(
			screen.getByRole("link", { name: "Ver reportes →" }),
		).toHaveAttribute("href", "/reportes");
		expect(
			screen.getByText(/Consulta los reportes detallados/),
		).toBeInTheDocument();
	});
});

describe("ReporteHeader", () => {
	it("renderiza título, subtítulo y children", () => {
		render(
			<MemoryRouter>
				<ReporteHeader
					titulo="Ventas"
					subtitulo="Detalle del periodo"
				>
					<button type="button">Exportar</button>
				</ReporteHeader>
			</MemoryRouter>,
		);
		expect(
			screen.getByRole("heading", { name: "Ventas" }),
		).toBeInTheDocument();
		expect(screen.getByText("Detalle del periodo")).toBeInTheDocument();
		expect(
			screen.getByRole("button", { name: "Exportar" }),
		).toBeInTheDocument();
		expect(screen.queryByTestId("rango-fechas")).not.toBeInTheDocument();
	});

	it("muestra el DateRangePicker cuando hay rango y onChange", () => {
		const onChange = vi.fn();
		render(
			<MemoryRouter>
				<ReporteHeader
					titulo="Compras"
					subtitulo="Proveedor"
					rango={RANGO}
					onChange={onChange}
				/>
			</MemoryRouter>,
		);
		const rango = screen.getByTestId("rango-fechas");
		expect(within(rango).getAllByDisplayValue(/\d{4}-\d{2}-\d{2}/)).toHaveLength(
			2,
		);
		const [del] = within(rango).getAllByDisplayValue(/\d{4}-\d{2}-\d{2}/);
		fireEvent.change(del, { target: { value: "2026-11-15" } });
		expect(onChange).toHaveBeenCalledWith(
			expect.objectContaining({ inicio: "2026-11-15" }),
		);
	});

	it("sin rango no monta el picker aunque exista onChange", () => {
		render(
			<MemoryRouter>
				<ReporteHeader
					titulo="KPIs"
					subtitulo="Resumen"
					onChange={vi.fn()}
				/>
			</MemoryRouter>,
		);
		expect(screen.queryByTestId("rango-fechas")).not.toBeInTheDocument();
	});
});
