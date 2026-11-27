import { Suspense, useState, type ReactNode } from "react";
import {
  Boxes,
  BarChart3,
  Bell,
  Building2,
  CalendarCheck2,
  CircleDollarSign,
  FileText,
  FolderCog,
  HardHat,
  History,
  KeyRound,
  Languages,
  LayoutDashboard,
  LogOut,
  Menu,
  MessagesSquare,
  Monitor,
  Moon,
  Percent,
  ReceiptText,
  Settings,
  ShoppingCart,
  Sun,
  Truck,
  Undo2,
  UserCog,
  Users2,
  Warehouse,
  X,
} from "lucide-react";
import { NavLink, Outlet, useNavigate } from "react-router-dom";

import { useAuthStore, tieneRol } from "@/store/auth";
import { useUiStore, type Tema } from "@/store/ui";
import { useT } from "@/i18n";
import { env } from "@/config/env";
import { spinners } from "@/components/router-utils";
import { apiCambiarPassword, apiLogout } from "@/lib/api/endpoints";
import { esApiError } from "@/lib/api/client";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { Input } from "@/components/ui/Input";
import { useToast } from "@/components/ui/Toast";
import { useInactivityTimeout } from "@/hooks/useInactivityTimeout";
import { NotificacionBell } from "@/components/layout/NotificacionBell";
import {
  useAutenticadoParaStream,
  useNotificacionesStream,
} from "@/store/notificaciones";

interface Usuario {
  username: string;
  empleado?: { nombreCompleto?: string };
  roles?: string[];
}

interface Item {
  clave: string;
  a: string;
  icono: ReactNode;
  roles?: string[];
}

const GRUPOS: { clave: string; items: Item[] }[] = [
  {
    clave: "operacion",
    items: [
      {
        clave: "inicio",
        a: "/dashboard",
        icono: <LayoutDashboard className="h-4 w-4" />,
      },
      {
        clave: "notificaciones",
        a: "/notificaciones",
        icono: <Bell className="h-4 w-4" />,
      },
      {
        clave: "chat",
        a: "/chat",
        icono: <MessagesSquare className="h-4 w-4" />,
      },
      {
        clave: "puntoVenta",
        a: "/pos",
        icono: <ReceiptText className="h-4 w-4" />,
        roles: ["VENDEDOR", "ENCARGADO_CAJA", "GERENTE", "ADMINISTRADOR"],
      },
    ],
  },
  {
    clave: "catalogos",
    items: [
      {
        clave: "productos",
        a: "/catalogo/productos",
        icono: <Boxes className="h-4 w-4" />,
      },
      {
        clave: "clientes",
        a: "/catalogo/clientes",
        icono: <Users2 className="h-4 w-4" />,
      },
      {
        clave: "promociones",
        a: "/catalogo/promociones",
        icono: <Percent className="h-4 w-4" />,
        roles: ["ADMINISTRADOR", "GERENTE"],
      },
      {
        clave: "proveedores",
        a: "/catalogo/proveedores",
        icono: <Truck className="h-4 w-4" />,
      },
      {
        clave: "catalogos",
        a: "/catalogos",
        icono: <FolderCog className="h-4 w-4" />,
        roles: ["ADMINISTRADOR"],
      },
    ],
  },
  {
    clave: "inventario",
    items: [
      {
        clave: "existencias",
        a: "/inventario/stock",
        icono: <Warehouse className="h-4 w-4" />,
      },
      {
        clave: "movimientos",
        a: "/inventario/movimientos",
        icono: <CalendarCheck2 className="h-4 w-4" />,
      },
      {
        clave: "traslados",
        a: "/inventario/traslados",
        icono: <HardHat className="h-4 w-4" />,
      },
      {
        clave: "conteos",
        a: "/inventario/conteos",
        icono: <Boxes className="h-4 w-4" />,
      },
    ],
  },
  {
    clave: "comercial",
    items: [
      {
        clave: "historial",
        a: "/ventas/historial",
        icono: <ReceiptText className="h-4 w-4" />,
      },
      {
        clave: "cobranza",
        a: "/ventas/cobranza",
        icono: <Building2 className="h-4 w-4" />,
      },
      {
        clave: "cotizaciones",
        a: "/ventas/cotizaciones",
        icono: <FileText className="h-4 w-4" />,
      },
      {
        clave: "rentas",
        a: "/ventas/rentas",
        icono: <HardHat className="h-4 w-4" />,
      },
      {
        clave: "devoluciones",
        a: "/ventas/devoluciones",
        icono: <Undo2 className="h-4 w-4" />,
      },
      {
        clave: "compras",
        a: "/compras/compras",
        icono: <ShoppingCart className="h-4 w-4" />,
      },
      {
        clave: "cuentasPagar",
        a: "/compras/cuentas-pagar",
        icono: <BarChart3 className="h-4 w-4" />,
      },
    ],
  },
  {
    clave: "administracion",
    items: [
      {
        clave: "caja",
        a: "/caja/cajas",
        icono: <Building2 className="h-4 w-4" />,
      },
      {
        clave: "almacenes",
        a: "/inventario/almacenes",
        icono: <Warehouse className="h-4 w-4" />,
        roles: ["ADMINISTRADOR"],
      },
      {
        clave: "gastos",
        a: "/caja/gastos",
        icono: <FileText className="h-4 w-4" />,
      },
      {
        clave: "ingresos",
        a: "/caja/ingresos",
        icono: <CircleDollarSign className="h-4 w-4" />,
      },
      {
        clave: "nomina",
        a: "/rrhh/nomina",
        icono: <Users2 className="h-4 w-4" />,
      },
      {
        clave: "empleados",
        a: "/rrhh/empleados",
        icono: <Users2 className="h-4 w-4" />,
        roles: ["ADMINISTRADOR"],
      },
      {
        clave: "usuarios",
        a: "/seguridad/usuarios",
        icono: <UserCog className="h-4 w-4" />,
        roles: ["ADMINISTRADOR"],
      },
      {
        clave: "roles",
        a: "/seguridad/roles",
        icono: <Settings className="h-4 w-4" />,
        roles: ["ADMINISTRADOR"],
      },
      {
        clave: "auditoria",
        a: "/seguridad/auditoria",
        icono: <History className="h-4 w-4" />,
        roles: ["ADMINISTRADOR", "AUDITOR"],
      },
      {
        clave: "facturas",
        a: "/fiscal/facturas",
        icono: <FileText className="h-4 w-4" />,
      },
      {
        clave: "configuracion",
        a: "/administracion/configuracion",
        icono: <Settings className="h-4 w-4" />,
        roles: ["ADMINISTRADOR"],
      },
    ],
  },
];

const TEMA_SIGUIENTE: Record<Tema, Tema> = {
  light: "dark",
  dark: "system",
  system: "light",
};
const ICONO_TEMA = { light: Sun, dark: Moon, system: Monitor };

function CambiarPasswordForm({
  onExito,
  onClose,
}: {
  onExito: () => void;
  onClose: () => void;
}) {
  const { error: mostrarError, success: mostrarExito } = useToast();
  const [actual, setActual] = useState("");
  const [nueva, setNueva] = useState("");
  const [confirmacion, setConfirmacion] = useState("");
  const [enviando, setEnviando] = useState(false);
  const [errorCampo, setErrorCampo] = useState<string | null>(null);

  const enviar = async () => {
    setErrorCampo(null);
    if (actual.length === 0 || nueva.length < 8) {
      setErrorCampo("La nueva contraseña debe tener al menos 8 caracteres.");
      return;
    }
    if (nueva !== confirmacion) {
      setErrorCampo("La confirmación no coincide.");
      return;
    }
    setEnviando(true);
    try {
      await apiCambiarPassword({
        passwordActual: actual,
        nuevaPassword: nueva,
      });
      mostrarExito("Contraseña actualizada.");
      onExito();
      onClose();
    } catch (err) {
      mostrarError(esApiError(err) ? err.mensajeParaUsuario() : String(err));
    } finally {
      setEnviando(false);
    }
  };

  return (
    <div className="space-y-3">
      <Input
        label="Contraseña actual"
        type="password"
        required
        value={actual}
        onChange={(e) => setActual(e.target.value)}
        autoComplete="current-password"
      />
      <Input
        label="Nueva contraseña (mín. 8)"
        type="password"
        required
        value={nueva}
        onChange={(e) => setNueva(e.target.value)}
        autoComplete="new-password"
      />
      <Input
        label="Confirmar nueva contraseña"
        type="password"
        required
        value={confirmacion}
        onChange={(e) => setConfirmacion(e.target.value)}
        autoComplete="new-password"
        error={errorCampo ?? undefined}
      />
      <div className="flex justify-end gap-2 pt-1">
        <Button variant="ghost" disabled={enviando} onClick={onClose}>
          Cancelar
        </Button>
        <Button disabled={enviando} onClick={enviar}>
          {enviando ? "Guardando…" : "Guardar"}
        </Button>
      </div>
    </div>
  );
}

function CambiarPasswordDialog({
  open,
  onClose,
}: {
  open: boolean;
  onClose: () => void;
}) {
  return (
    <Dialog
      open={open}
      onClose={onClose}
      title="Cambiar contraseña"
      width="max-w-md"
    >
      {open && (
        <CambiarPasswordForm onExito={() => undefined} onClose={onClose} />
      )}
    </Dialog>
  );
}

function SidebarNav() {
  const roles = useAuthStore((s) => s.usuario?.roles);
  const t = useT();
  return (
    <nav
      aria-label={t("appshell.navegacion")}
      className="flex-1 space-y-4 overflow-y-auto px-3 py-3"
    >
      {GRUPOS.map((grupo) => {
        const visibles = grupo.items.filter((i) => tieneRol(roles, i.roles));
        if (visibles.length === 0) return null;
        return (
          <div key={grupo.clave}>
            <p className="px-2 pb-1 text-[11px] font-semibold uppercase tracking-wider text-sidebar-muted">
              {t(`appshell.grupos.${grupo.clave}`)}
            </p>
            <ul className="space-y-0.5">
              {visibles.map((i) => (
                <li key={i.a}>
                  <NavLink
                    to={i.a}
                    className={({ isActive }) =>
                      `flex items-center gap-2 rounded-md px-2 py-1.5 text-sm transition-colors ${
                        isActive
                          ? "bg-sidebar-active font-medium text-sidebar-active-foreground"
                          : "text-sidebar-foreground hover:bg-sidebar-hover"
                      }`
                    }
                  >
                    {i.icono}
                    {t(`appshell.items.${i.clave}`)}
                  </NavLink>
                </li>
              ))}
            </ul>
          </div>
        );
      })}
    </nav>
  );
}

function Preferencias() {
  const t = useT();
  const tema = useUiStore((s) => s.tema);
  const idioma = useUiStore((s) => s.idioma);
  const setTema = useUiStore((s) => s.setTema);
  const setIdioma = useUiStore((s) => s.setIdioma);
  const IconoTema = ICONO_TEMA[tema];

  return (
    <div className="flex items-center gap-1.5 rounded-md border border-line bg-surface p-1 text-muted shadow-sm">
      <button
        type="button"
        onClick={() => setTema(TEMA_SIGUIENTE[tema])}
        className="rounded p-1.5 hover:bg-warmbg hover:text-primary"
        aria-label={t("auth.tema.cambiar")}
        title={t(`auth.tema.${tema}`)}
      >
        <IconoTema className="h-4 w-4" />
      </button>
      <button
        type="button"
        onClick={() => setIdioma(idioma === "es" ? "en" : "es")}
        className="inline-flex items-center gap-1 rounded px-2 py-1 text-xs font-semibold uppercase hover:bg-warmbg hover:text-primary"
        aria-label={t("auth.idioma.cambiar")}
        title={t("auth.idioma.cambiar")}
      >
        <Languages className="h-3.5 w-3.5" />
        {idioma === "es" ? "EN" : "ES"}
      </button>
    </div>
  );
}



// Componente auxiliar reutilizable para renderizar los datos del usuario de forma segura
function UsuarioPerfil({ usuario }: { usuario: Usuario }) {
  const nombre = usuario.empleado?.nombreCompleto ?? usuario.username;
  const inicial = nombre.charAt(0) ?? "?";
  const roles = usuario.roles?.length ? usuario.roles.join(", ") : "Sin rol";

  return (
      <div className="flex items-center gap-2 text-sm text-sidebar-foreground">
      <span
          className="flex h-8 w-8 select-none items-center justify-center rounded-full bg-sidebar-hover font-semibold uppercase text-primary"
          aria-hidden="true"
      >
        {inicial}
      </span>
        <div className="min-w-0 leading-tight">
          <p className="truncate font-medium text-sidebar-foreground">{nombre}</p>
          <p className="truncate text-[11px] text-sidebar-muted">{roles}</p>
        </div>
      </div>
  );
}

export function AppShell() {
  const [menuAbierto, setMenuAbierto] = useState(false);
  const [passwordAbierto, setPasswordAbierto] = useState(false);
  const t = useT();
  const usuario = useAuthStore((s) => s.usuario);
  const clearSession = useAuthStore((s) => s.clearSession);
  const navigate = useNavigate();
  const appVersion = env.appVersion;
  // Logout automático por inactividad.
  useInactivityTimeout();
  // Stream SSE de notificaciones (vive mientras haya sesión).
  useNotificacionesStream(useAutenticadoParaStream());

  const cerrarSesion = async () => {
    // El refresh vive en cookie HttpOnly; basta con llamar a /auth/logout
    // (el browser adjunta la cookie) y limpiar el store local.
    try {
      await apiLogout();
    } catch {
      // best-effort: si falla, igual limpiamos local
    }
    clearSession();
    navigate("/login", { replace: true });
  };

  return (
      <div className="flex min-h-screen">
        {/* Sidebar escritorio */}
        <aside className="fixed inset-y-0 left-0 z-40 hidden w-60 flex-col bg-sidebar lg:flex">
          {/* Cabecera Sidebar */}
          <div className="flex h-14 items-center gap-2 border-b border-line px-4">
          <span
              className="flex h-7 w-7 select-none items-center justify-center rounded bg-primary text-lg font-black text-on-primary"
              aria-hidden="true"
          >
            T
          </span>
            <div className="leading-tight">
              <p className="text-sm font-semibold text-sidebar-foreground">
                {t("appshell.marca")} - {appVersion}
              </p>
              <p className="text-[11px] text-sidebar-muted">
                {t("appshell.subtitulo")}
              </p>
            </div>
          </div>

          {/* Navegación */}
          <SidebarNav />

          {/* Footer Sidebar (Fijo abajo con mt-auto) */}
          <div className="mt-auto border-t border-line p-3">
            {usuario && <UsuarioPerfil usuario={usuario} />}

            <div className="mt-2 flex flex-col gap-1">
              <Button
                  variant="ghost"
                  size="sm"
                  onClick={cerrarSesion}
                  className="w-full justify-start text-sidebar-foreground hover:bg-sidebar-hover"
              >
                <LogOut className="mr-2 h-4 w-4" />
                {t("appshell.cerrarSesion")}
              </Button>
              <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => setPasswordAbierto(true)}
                  className="w-full justify-start text-sidebar-foreground hover:bg-sidebar-hover"
                  aria-label="Cambiar contraseña"
              >
                <KeyRound className="mr-2 h-4 w-4" />
                Cambiar contraseña
              </Button>
            </div>
          </div>
        </aside>

        {/* Topbar móvil */}
        <header className="fixed inset-x-0 top-0 z-40 flex h-14 items-center justify-between bg-sidebar px-3 lg:hidden">
          <button
              type="button"
              onClick={() => setMenuAbierto(true)}
              aria-label={t("appshell.abrirMenu")}
              className="rounded p-1 text-sidebar-foreground hover:bg-sidebar-hover transition-colors"
          >
            <Menu className="h-6 w-6" />
          </button>
          <p className="text-sm font-semibold text-sidebar-foreground">
            {t("appshell.marca")}
          </p>
          <button
              type="button"
              onClick={cerrarSesion}
              aria-label={t("appshell.cerrarSesion")}
              className="rounded p-1 text-sidebar-foreground hover:bg-sidebar-hover transition-colors"
          >
            <LogOut className="h-5 w-5" />
          </button>
        </header>

        {/* Drawer móvil */}
        {menuAbierto && (
            <div
                className="fixed inset-0 z-50 flex lg:hidden"
                role="dialog"
                aria-modal="true"
            >
              {/* Backdrop de fondo */}
              <div
                  className="flex-1 bg-black/40 backdrop-blur-xs"
                  onClick={() => setMenuAbierto(false)}
                  aria-hidden="true"
              />
              <aside className="flex w-72 flex-col bg-sidebar shadow-xl">
                <div className="flex h-14 items-center justify-between border-b border-line px-4">
                  <p className="text-sm font-semibold text-sidebar-foreground">
                    {t("appshell.menu")}
                  </p>
                  <button
                      type="button"
                      onClick={() => setMenuAbierto(false)}
                      aria-label={t("appshell.cerrarMenu")}
                      className="rounded p-1 text-sidebar-muted hover:bg-sidebar-hover transition-colors"
                  >
                    <X className="h-5 w-5" />
                  </button>
                </div>

                {/* Navegación y Perfil en móvil si lo deseas clonar */}
                <div className="flex-1 overflow-y-auto">
                  <SidebarNav />
                </div>

                {/* Perfil opcional en la parte baja del móvil */}
                {usuario && (
                    <div className="border-t border-line p-4">
                      <UsuarioPerfil usuario={usuario} />
                    </div>
                )}
              </aside>
            </div>
        )}

        {/* Contenedor Principal */}
        <main className="min-w-0 flex-1 px-4 pb-10 pt-16 lg:ml-60 lg:pt-3">
          <div className="mx-auto mb-3 flex max-w-350 items-center justify-end gap-2">
            <NotificacionBell />
            <Preferencias />
          </div>
          <div className="mx-auto max-w-350">
            <Suspense fallback={spinners.full}>
              <Outlet />
            </Suspense>
          </div>
        </main>

        {/* Modales */}
        <CambiarPasswordDialog
            open={passwordAbierto}
            onClose={() => setPasswordAbierto(false)}
        />
      </div>
  );
}




