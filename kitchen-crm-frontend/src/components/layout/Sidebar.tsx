/**
 * Sidebar Component
 * HOCH ERP shell: grouped navigation with uppercase section labels,
 * collapsible to an icon rail. Active item gets a soft accent fill.
 */

import { useEffect } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { useAppSelector } from '../../app/hooks';
import {
  LayoutDashboard,
  Users,
  Package,
  FileText,
  Hammer,
  Settings,
  ChevronLeft,
  ChevronRight,
  X,
  Store,
  Building2,
  IdCard,
  ShieldCheck,
  LifeBuoy,
  Refrigerator,
  BellRing,
  Ruler,
  Palette,
  CalendarCheck,
  Wrench,
} from 'lucide-react';
import clsx from 'clsx';
import logo from '../../assets/logo.png';
import { ROUTES } from '../../routes/routes.config';
import { useGetDesignMeQuery } from '../../features/design/designAPI';
import { DesignersPanel } from '../../features/design/components/DesignersPanel';
import { usePermissions } from '../../features/permissions/usePermissions';
import type { PermissionKey } from '../../features/permissions/types';

export interface MenuItem {
  label: string;
  path: string;
  icon: React.ReactNode;
  badge?: string;
  adminOnly?: boolean;
  /** Shown to super admins and to staff whose type is Designer. */
  designersAndAdmins?: boolean;
  /** Hidden from staff whose type has not been allowed this (Permissions page); a list means any of them. */
  permission?: PermissionKey | PermissionKey[];
}

export interface NavGroup {
  label: string;
  items: MenuItem[];
}

export interface SidebarProps {
  isCollapsed: boolean;
  onToggle: () => void;
  /** Phone width: the menu is a drawer over the page, always with its labels. */
  isMobile?: boolean;
  isMobileOpen?: boolean;
  onMobileClose?: () => void;
}

const ACCENT_SOFT = 'color-mix(in oklab, var(--color-primary-600) 16%, transparent)';

const navGroups: NavGroup[] = [
  {
    label: 'Overview',
    items: [{ label: 'Dashboard', path: ROUTES.DASHBOARD, icon: <LayoutDashboard size={18} /> }],
  },
  {
    label: 'Sales',
    items: [
      { label: 'Customers', path: ROUTES.CUSTOMERS, icon: <Users size={18} />, permission: 'customers.view' },
      { label: 'Quotations', path: ROUTES.QUOTATIONS, icon: <FileText size={18} />, permission: 'quotations.view' },
      { label: 'Appliance & Quartz', path: ROUTES.APPLIANCE_QUARTZ, icon: <Refrigerator size={18} />, permission: 'appliance.view' },
      {
        label: 'Reminders',
        path: ROUTES.REMINDERS,
        icon: <BellRing size={18} />,
        // The page also holds the to-do list and the tasks given to them: shown while any of it is allowed.
        permission: ['reminders.view', 'tasks.todos', 'tasks.mine'],
      },
    ],
  },
  {
    label: 'Operations',
    items: [
      { label: 'Designs', path: ROUTES.DESIGNS, icon: <Palette size={18} />, designersAndAdmins: true, permission: 'designs.view' },
      { label: 'Production', path: ROUTES.PRODUCTION, icon: <Hammer size={18} />, permission: 'production.view' },
      { label: 'Service', path: ROUTES.SERVICE, icon: <Wrench size={18} />, permission: 'service.view' },
      { label: 'Products', path: ROUTES.PRODUCTS, icon: <Package size={18} />, permission: 'products.view' },
      { label: 'Laser Meter', path: ROUTES.LASER_METER, icon: <Ruler size={18} /> },
    ],
  },
  {
    // Income & Expenses is deliberately NOT listed. The module is concealed and reached only via
    // the unlock passphrase; the group keeps its shape from Vendors so nothing looks removed.
    label: 'Finance',
    items: [
      { label: 'Vendors', path: ROUTES.VENDORS, icon: <Store size={18} />, permission: 'vendors.view' },
    ],
  },
  {
    label: 'People',
    items: [
      { label: 'Architects', path: ROUTES.ARCHITECTS, icon: <Building2 size={18} />, permission: 'architects.view' },
      { label: 'Staff', path: ROUTES.STAFF, icon: <IdCard size={18} />, adminOnly: true },
      {
        label: 'Attendance',
        path: ROUTES.ATTENDANCE,
        icon: <CalendarCheck size={18} />,
        // Their own days, their leave, or everyone's register: shown while any of it is allowed.
        permission: ['attendance.mark', 'attendance.leave', 'attendance.register'],
      },
    ],
  },
  {
    label: 'System',
    items: [
      { label: 'Tickets', path: ROUTES.TICKETS, icon: <LifeBuoy size={18} />, permission: 'tickets.raise' },
      { label: 'Permissions', path: ROUTES.PERMISSIONS, icon: <ShieldCheck size={18} />, adminOnly: true },
      { label: 'Settings', path: ROUTES.SETTINGS, icon: <Settings size={18} />, adminOnly: true },
    ],
  },
];

export const Sidebar = ({ isCollapsed, onToggle, isMobile = false, isMobileOpen = false, onMobileClose }: SidebarProps) => {
  const location = useLocation();
  const currentUser = useAppSelector((state) => state.auth.user);
  const isSuperAdmin = currentUser?.role === 'ROLE_SUPER_ADMIN';
  const { data: designMe } = useGetDesignMeQuery(undefined, { skip: !currentUser });
  const isDesigner = !!designMe?.designer;
  // Admin staff follow the designs and attach plan documents, so they work in Designs as well.
  const coordinatesDesigns = !!designMe?.canCoordinate;
  const { can, ready: permissionsReady } = usePermissions();

  const isActive = (path: string) =>
    location.pathname === path || location.pathname.startsWith(path + '/');

  // Close sidebar when clicking outside on mobile
  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      const target = event.target as HTMLElement;
      if (isMobileOpen && !target.closest('.sidebar-container') && !target.closest('.mobile-menu-button')) {
        onMobileClose?.();
      }
    };

    const handleKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onMobileClose?.();
      }
    };

    if (isMobileOpen) {
      document.addEventListener('mousedown', handleClickOutside);
      document.addEventListener('keydown', handleKey);
      document.body.style.overflow = 'hidden';
    } else {
      document.body.style.overflow = '';
    }

    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKey);
      document.body.style.overflow = '';
    };
  }, [isMobileOpen, onMobileClose]);

  return (
    <>
      {/* Mobile Overlay */}
      {isMobileOpen && (
        <div
          className="fixed inset-0 bg-black/50 z-40 md:hidden transition-opacity"
          onClick={onMobileClose}
          aria-hidden="true"
        />
      )}

      {/* Sidebar */}
      <div
        className={clsx(
          'sidebar-container h-[100dvh] bg-background-800 border-r border-background-600 transition-all duration-200 flex flex-col z-50 shrink-0',
          'fixed md:relative inset-y-0 left-0',
          isMobileOpen ? 'translate-x-0 shadow-2xl' : '-translate-x-full md:translate-x-0',
          isMobile ? 'w-[264px] max-w-[85vw]' : isCollapsed ? 'w-16' : 'w-[238px]'
        )}
        aria-hidden={isMobile && !isMobileOpen ? true : undefined}
        inert={isMobile && !isMobileOpen ? true : undefined}
      >
        {/* Brand */}
        <div
          className={clsx(
            'border-b border-background-600',
            isCollapsed
              ? 'flex flex-col items-center gap-2 py-3 px-2'
              : 'flex items-center gap-2.5 px-3.5 min-h-[58px]'
          )}
        >
          <img
            src={logo}
            alt="THE HOCH - Kitchens & Wardrobes"
            className={clsx(
              'brand-logo object-contain shrink-0',
              isCollapsed ? 'h-6 max-w-[44px]' : 'h-9 max-w-[160px]'
            )}
          />
          <button
            onClick={isMobile ? onMobileClose : onToggle}
            title={isMobile ? 'Close menu' : isCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-label={isMobile ? 'Close menu' : isCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            className={clsx(
              'rounded-lg flex items-center justify-center text-text-500 hover:text-text-900 hover:bg-background-600 transition-colors shrink-0',
              isMobile ? 'w-9 h-9' : 'w-[26px] h-[26px]',
              !isCollapsed && 'ml-auto'
            )}
          >
            {isMobile ? <X size={18} /> : isCollapsed ? <ChevronRight size={15} /> : <ChevronLeft size={15} />}
          </button>
        </div>

        {/* Navigation */}
        <nav className="flex-1 overflow-y-auto overflow-x-hidden px-2.5 py-3 flex flex-col gap-4">
          {navGroups.map((group) => {
            const items = group.items.filter(
              (item) =>
                (!item.adminOnly || isSuperAdmin) &&
                (!item.designersAndAdmins || isSuperAdmin || isDesigner || coordinatesDesigns) &&
                // Kept while the answers load, so the menu does not jump for people who may see it.
                (!item.permission ||
                  !permissionsReady ||
                  (Array.isArray(item.permission) ? item.permission.some(can) : can(item.permission)))
            );
            if (items.length === 0) return null;
            return (
              <div key={group.label} className="flex flex-col gap-0.5">
                {!isCollapsed && (
                  <div className="text-[10.5px] font-semibold tracking-[0.09em] uppercase text-text-500 px-2.5 mb-1">
                    {group.label}
                  </div>
                )}
                {items.map((item) => {
                  const active = isActive(item.path);
                  return (
                    <Link
                      key={item.path}
                      to={item.path}
                      title={item.label}
                      onClick={() => {
                        if (isMobileOpen) onMobileClose?.();
                      }}
                      className={clsx(
                        'flex items-center gap-2.5 rounded-[9px] text-[13.5px] whitespace-nowrap transition-colors sidebar-nav-item',
                        isCollapsed ? 'justify-center py-2.5 px-0' : isMobile ? 'py-2.5 px-2.5' : 'py-2 px-2.5',
                        active
                          ? 'font-semibold text-primary-600'
                          : 'font-medium text-text-700 hover:bg-background-700 hover:text-text-900'
                      )}
                      style={active ? { background: ACCENT_SOFT } : undefined}
                    >
                      <span className="shrink-0">{item.icon}</span>
                      {!isCollapsed && <span className="flex-1 overflow-hidden text-ellipsis">{item.label}</span>}
                      {!isCollapsed && item.badge && (
                        <span className="ml-auto text-[11px] font-semibold px-1.5 py-px rounded-full bg-background-600 text-text-700 tabular-nums">
                          {item.badge}
                        </span>
                      )}
                    </Link>
                  );
                })}
              </div>
            );
          })}
          {/* Who is designing what — admins only (designers see their own work under Designs). */}
          {isSuperAdmin && (
            <DesignersPanel
              collapsed={isCollapsed}
              onNavigate={() => {
                if (isMobileOpen) onMobileClose?.();
              }}
            />
          )}
        </nav>

        {/* Footer */}
        {!isCollapsed && (
          <div className="px-4 py-3.5 border-t border-background-600 text-[11px] text-text-500 leading-relaxed">
            HOCH ERP v2.0
            <br />
            © 2026 All rights reserved
          </div>
        )}
      </div>
    </>
  );
};

export default Sidebar;
