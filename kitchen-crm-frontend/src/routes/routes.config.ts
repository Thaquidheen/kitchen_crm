/**
 * Route configuration constants
 * Centralized route paths for easy maintenance
 */

export const ROUTES = {
  // Public routes
  LOGIN: '/login',
  SIGNUP: '/signup',
  FORGOT_PASSWORD: '/forgot-password',
  RESET_PASSWORD: '/reset-password',
  APPROVAL: '/sign/:token',

  // Private routes
  DASHBOARD: '/dashboard',
  COMPONENTS: '/components',
  COMPONENTS_ADVANCED: '/components/advanced',

  // Customer routes
  CUSTOMERS: '/customers',
  CUSTOMERS_DETAIL: '/customers/:id',
  SITE_MEASUREMENT: '/customers/:id/site-measurement',


  // Production routes
  PRODUCTION: '/production',
  PRODUCTION_DETAIL: '/production/customer/:customerId',

  // Product routes
  PRODUCTS: '/products',
  PRODUCTS_CATEGORIES: '/products/categories',
  PRODUCTS_BRANDS: '/products/brands',
  PRODUCTS_MATERIALS: '/products/materials',
  PRODUCTS_CABINETS: '/products/cabinets',
  PRODUCTS_DOORS: '/products/doors',
  PRODUCTS_ACCESSORIES: '/products/accessories',
  PRODUCTS_LIGHTING: '/products/lighting',

  // Quotation routes
  QUOTATIONS: '/quotations',
  QUOTATIONS_NEW: '/quotations/new',
  QUOTATIONS_DETAIL: '/quotations/:id',
  QUOTATIONS_EDIT: '/quotations/:id/edit',

  // Appliance & Quartz routes
  APPLIANCE_QUARTZ: '/appliance-quartz',

  // Reminder routes
  REMINDERS: '/reminders',
  DESIGNS: '/designs',


  // Finance routes (Income & Expenses, super-admin only)
  FINANCE: '/finance',
  FINANCE_DETAIL: '/finance/:financeId',

  // Settings routes
  SETTINGS: '/settings',
  SETTINGS_MARGINS: '/settings/margins',
  SETTINGS_COMPANY: '/settings/company',

  // Vendor routes
  VENDORS: '/vendors',

  // Architect routes
  ARCHITECTS: '/architects',

  // Staff routes
  STAFF: '/staff',
  // Check in / out, the register, leave and office rules (each tab follows its own permission)
  ATTENDANCE: '/attendance',
  PERMISSIONS: '/permissions',
  // Bugs in the CRM and wishes for new features: staff raise them, the administrator works on them
  TICKETS: '/tickets',
  TICKET_NEW: '/tickets/new',
  TICKET_DETAIL: '/tickets/:id',
  SERVICE: '/service',
  SERVICE_NEW: '/service/new',
  SERVICE_DETAIL: '/service/:id',

  // Laser meter: settings for everyone; Device Lab + adapters tabs for admins
  LASER_METER: '/laser-meter',
} as const;

// Helper functions to generate dynamic routes
export const getCustomerDetailRoute = (id: number) => `/customers/${id}`;
export const getTicketRoute = (id: number) => `/tickets/${id}`;
export const getComplaintRoute = (id: number) => `/service/${id}`;
/** Register a complaint, with the customer already chosen when coming from their page. */
export const getNewComplaintRoute = (customerId?: number) => (customerId ? `/service/new?customer=${customerId}` : '/service/new');
export const getSiteMeasurementRoute = (id: number) => `/customers/${id}/site-measurement`;
export const getProductionDetailRoute = (customerId: number) =>
  `/production/customer/${customerId}`;
export const getQuotationDetailRoute = (id: number) => `/quotations/${id}`;
export const getQuotationEditRoute = (id: number) => `/quotations/${id}/edit`;
export const getFinanceDetailRoute = (financeId: number) => `/finance/${financeId}`;
export const getApprovalRoute = (token: string) => `/sign/${token}`;

export default ROUTES;
