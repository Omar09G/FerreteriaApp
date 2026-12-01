import http from "./client";
import type {
  CierreDiario,
  Envelope,
  InformeEnvio,
  InformeEstado,
  Inventario,
  MejorCliente,
  MejorDiaVenta,
  MejoresCategorias,
  MejorVendedor,
  MovimientoInventario,
  Narrativa,
  PageEnvelope,
  ProductosSinMovimiento,
  ResumenDashboard,
  ResumenSemanalInformeEnvio,
  ResumenSemanalInformeEstado,
  SinMovInformeEnvio,
  SinMovInformeEstado,
  StockBajoInformeEnvio,
  StockBajoInformeEstado,
  TopProducto,
  VentaPorHora,
  VentaTotal,
} from "./types";

function rango(inicio: string, fin: string): Record<string, string> {
  return { fechaInicio: inicio, fechaFin: fin };
}

export async function apiDashboard(
  inicio: string,
  fin: string,
): Promise<ResumenDashboard> {
  const { data } = await http.get<Envelope<ResumenDashboard>>(
    "/reportes/dashboard",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

/** Narrativa del día (hoy vs ayer + producto estrella) para el dashboard. */
export async function apiNarrativa(): Promise<Narrativa> {
  const { data } = await http.get<Envelope<Narrativa>>("/reportes/narrativa");
  return data.data;
}

export async function apiEnviarInforme(
  inicio: string,
  fin: string,
): Promise<InformeEnvio> {
  const { data } = await http.post<Envelope<InformeEnvio>>(
    "/reportes/dashboard/informe",
    null,
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiInformeEstado(
  inicio: string,
  fin: string,
): Promise<InformeEstado> {
  const { data } = await http.get<Envelope<InformeEstado>>(
    "/reportes/dashboard/informe/estado",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

/** Recordatorio manual de stock bajo (mismo contenido del JOB 09:15). */
export async function apiEnviarStockBajoInforme(): Promise<StockBajoInformeEnvio> {
  const { data } = await http.post<Envelope<StockBajoInformeEnvio>>(
    "/reportes/stock-bajo/informe",
    {},
  );
  return data.data;
}

/** Estado del recordatorio de stock bajo de hoy (avisa si ya se envió). */
export async function apiEstadoStockBajoInforme(): Promise<StockBajoInformeEstado> {
  const { data } = await http.get<Envelope<StockBajoInformeEstado>>(
    "/reportes/stock-bajo/informe/estado",
  );
  return data.data;
}

/** Envío manual del informe semanal de productos sin movimiento. */
export async function apiEnviarProductosSinMovInforme(): Promise<SinMovInformeEnvio> {
  const { data } = await http.post<Envelope<SinMovInformeEnvio>>(
    "/reportes/productos-sin-movimiento/informe",
    {},
  );
  return data.data;
}

/** Estado del informe de productos sin movimiento de hoy. */
export async function apiEstadoProductosSinMovInforme(): Promise<SinMovInformeEstado> {
  const { data } = await http.get<Envelope<SinMovInformeEstado>>(
    "/reportes/productos-sin-movimiento/informe/estado",
  );
  return data.data;
}

/** Envío manual del resumen semanal comercial (rango opcional ISO). */
export async function apiEnviarResumenSemanalInforme(rango?: {
  fechaInicio?: string;
  fechaFin?: string;
}): Promise<ResumenSemanalInformeEnvio> {
  const params: Record<string, string> = {};
  if (rango?.fechaInicio) params.fechaInicio = rango.fechaInicio;
  if (rango?.fechaFin) params.fechaFin = rango.fechaFin;
  const { data } = await http.post<Envelope<ResumenSemanalInformeEnvio>>(
    "/reportes/resumen-semanal/informe",
    {},
    Object.keys(params).length ? { params } : undefined,
  );
  return data.data;
}

/** Estado del resumen semanal de la semana en curso. */
export async function apiEstadoResumenSemanalInforme(): Promise<ResumenSemanalInformeEstado> {
  const { data } = await http.get<Envelope<ResumenSemanalInformeEstado>>(
    "/reportes/resumen-semanal/informe/estado",
  );
  return data.data;
}

export async function apiVentasTotales(
  inicio: string,
  fin: string,
): Promise<VentaTotal[]> {
  const { data } = await http.get<Envelope<VentaTotal[]>>(
    "/reportes/ventas-totales",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiTopProductos(
  inicio: string,
  fin: string,
): Promise<TopProducto[]> {
  const { data } = await http.get<Envelope<TopProducto[]>>(
    "/reportes/top-productos",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiHorasPico(
  inicio: string,
  fin: string,
): Promise<VentaPorHora[]> {
  const { data } = await http.get<Envelope<VentaPorHora[]>>(
    "/reportes/horas-pico",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiMejoresDias(
  inicio: string,
  fin: string,
): Promise<MejorDiaVenta[]> {
  const { data } = await http.get<Envelope<MejorDiaVenta[]>>(
    "/reportes/mejores-dias",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiMejoresClientes(
  inicio: string,
  fin: string,
): Promise<MejorCliente[]> {
  const { data } = await http.get<Envelope<MejorCliente[]>>(
    "/reportes/mejores-clientes",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiMejoresVendedores(
  inicio: string,
  fin: string,
): Promise<MejorVendedor[]> {
  const { data } = await http.get<Envelope<MejorVendedor[]>>(
    "/reportes/mejores-vendedores",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiCierreDiario(
  inicio: string,
  fin: string,
): Promise<CierreDiario[]> {
  const { data } = await http.get<Envelope<CierreDiario[]>>(
    "/reportes/cierre-diario",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiMejoresCategorias(
  inicio: string,
  fin: string,
): Promise<MejoresCategorias[]> {
  const { data } = await http.get<Envelope<MejoresCategorias[]>>(
    "/reportes/mejores-categorias",
    { params: rango(inicio, fin) },
  );
  return data.data;
}

export async function apiProductosSinMovimiento(): Promise<
  ProductosSinMovimiento[]
> {
  const { data } = await http.get<Envelope<ProductosSinMovimiento[]>>(
    "/reportes/productos-sin-movimiento",
  );
  return data.data;
}

export async function apiMovimientos(p: {
  inicio: string;
  fin: string;
  productoId?: number;
  almacenId?: number;
  page: number;
  size: number;
  sort?: string;
}): Promise<PageEnvelope<MovimientoInventario>> {
  const params: Record<string, string | number> = {
    fechaInicio: p.inicio,
    fechaFin: p.fin,
    page: p.page,
    size: p.size,
  };
  if (p.productoId) params.productoId = p.productoId;
  if (p.almacenId) params.almacenId = p.almacenId;
  if (p.sort) params.sort = p.sort;
  const { data } = await http.get<PageEnvelope<MovimientoInventario>>(
    "/movimientos",
    { params },
  );
  return data;
}

export async function apiStock(p: {
  almacenId?: number;
  soloBajoStock?: boolean;
  page: number;
  size: number;
}): Promise<PageEnvelope<Inventario>> {
  const params: Record<string, string | number | boolean> = {
    page: p.page,
    size: p.size,
  };
  if (p.almacenId) params.almacenId = p.almacenId;
  if (p.soloBajoStock) params.soloBajoStock = p.soloBajoStock;
  const { data } = await http.get<PageEnvelope<Inventario>>("/inventario", {
    params,
  });
  return data;
}
