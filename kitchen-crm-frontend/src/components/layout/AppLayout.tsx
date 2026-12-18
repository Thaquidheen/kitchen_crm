/**
 * AppLayout Component
 * Main application layout with sidebar, header, and content area
 */

import { useState, useEffect, useRef, type ReactNode } from 'react';
import { useLocation } from 'react-router-dom';
import { useAppDispatch, useAppSelector } from '../../app/hooks';
import { lock, selectFinanceKey } from '../../features/finance/financeAccessSlice';
import Sidebar from './Sidebar';
import Header from './Header';
import Footer from './Footer';

export interface AppLayoutProps {
  children: ReactNode;
  showFooter?: boolean;
}

// Below Tailwind's md breakpoint the menu is a drawer that slides over the page.
const MOBILE_QUERY = '(max-width: 767.98px)';
const isMobileNow = () => typeof window !== 'undefined' && window.matchMedia(MOBILE_QUERY).matches;

export const AppLayout = ({ children, showFooter = false }: AppLayoutProps) => {
  // The desktop choice (full or icon rail) is kept apart from the phone drawer, so going to a
  // phone width and back does not lose it, and the drawer always opens with its labels.
  const [isSidebarCollapsed, setIsSidebarCollapsed] = useState(false);
  const [isMobile, setIsMobile] = useState(isMobileNow);
  const [isMobileOpen, setIsMobileOpen] = useState(false);

  // The concealed reporting module hides again the instant you LEAVE it.
  //
  // "Leaving" has to mean a transition out, not merely "not currently inside". The unlock is
  // dispatched from the header while the user is still on /dashboard, and Redux commits that
  // synchronously while the router's navigation commits in a later transition — so a plain
  // `!isInside` test fired first, re-locked immediately, and the route the navigation landed on
  // was already locked again. The correct passphrase did nothing at all.
  //
  // Tracking the previous location fixes that: locking requires having actually been inside.
  const location = useLocation();
  const dispatch = useAppDispatch();
  const reportingKey = useAppSelector(selectFinanceKey);
  const rawKey = useAppSelector((state) => state.financeAccess.key);
  const wasInsideRef = useRef(false);

  useEffect(() => {
    const p = location.pathname;
    const inside = p === '/finance' || p.startsWith('/finance/');
    if (wasInsideRef.current && !inside && rawKey) {
      dispatch(lock());
    }
    wasInsideRef.current = inside;
  }, [location.pathname, rawKey, dispatch]);

  // An EXPIRED key must be dropped from the store, not just hidden by the selector. prepareHeaders
  // reads the raw value, so a key left lying there kept being attached to every unrelated request
  // for the rest of the session.
  useEffect(() => {
    if (rawKey && !reportingKey) {
      dispatch(lock());
    }
  }, [rawKey, reportingKey, dispatch]);

  // Follow the width: crossing the breakpoint closes the drawer. A plain resize does not, because
  // a phone's address bar showing or hiding resizes the window while the drawer is in use.
  useEffect(() => {
    const query = window.matchMedia(MOBILE_QUERY);
    const onChange = () => {
      setIsMobile(query.matches);
      setIsMobileOpen(false);
    };
    query.addEventListener('change', onChange);
    return () => query.removeEventListener('change', onChange);
  }, []);

  // A page change by any route (the back gesture, a link inside the page) closes the drawer, not
  // only a tap on one of its own links.
  useEffect(() => {
    setIsMobileOpen(false);
  }, [location.pathname]);

  const toggleSidebar = () => {
    if (isMobile) {
      setIsMobileOpen((open) => !open);
    } else {
      setIsSidebarCollapsed((collapsed) => !collapsed);
    }
  };

  const closeMobileSidebar = () => {
    setIsMobileOpen(false);
  };

  return (
    <div className="flex h-[100dvh] bg-background-900 overflow-hidden">
      {/* Sidebar */}
      <Sidebar
        isCollapsed={isSidebarCollapsed && !isMobile}
        onToggle={toggleSidebar}
        isMobile={isMobile}
        isMobileOpen={isMobileOpen}
        onMobileClose={closeMobileSidebar}
      />

      {/* Main Content Area. min-w-0 lets it shrink below its content's width, so a wide table
          scrolls inside its own box instead of pushing the whole page sideways on a phone. */}
      <div className="flex-1 min-w-0 flex flex-col overflow-hidden">
        {/* Header */}
        <Header
          onMenuClick={toggleSidebar}
          showMenuButton
        />

        {/* Main Content
            This element — not the window — is the app's scroll container. The id is the
            handle scroll-driven content uses to attach to it (see KitchenBuildPanel). */}
        <main id="dashboard-main" className="flex-1 overflow-y-auto">
          <div className="p-3 sm:p-4 md:p-6">{children}</div>
        </main>

        {/* Footer (optional) */}
        {showFooter && <Footer />}
      </div>
    </div>
  );
};

export default AppLayout;
