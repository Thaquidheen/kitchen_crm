// Quotation Types based on backend DTOs

export const QuotationStatus = {
  DRAFT: 'DRAFT',
  ON_HOLD: 'ON_HOLD',
  COMPLETE: 'COMPLETE',
  APPROVED: 'APPROVED',
  CANCELLED: 'CANCELLED'
} as const;

export type QuotationStatus = typeof QuotationStatus[keyof typeof QuotationStatus];

// Base quotation line item interface

/**
 * Margin codes (the administrator names margin percentages, e.g. R = 45%). Staff shown margins as
 * codes get these instead of the percentages; null = no code stands for the margin ("Custom").
 */
export interface MarginCodeFields {
  accessoriesMarginCode?: string | null;
  cabinetsMarginCode?: string | null;
  doorsMarginCode?: string | null;
  lightingMarginCode?: string | null;
  miscellaneousMarginCode?: string | null;
  accessoriesMrpMarginCode?: string | null;
  cabinetsMrpMarginCode?: string | null;
  doorsMrpMarginCode?: string | null;
  lightingMrpMarginCode?: string | null;
  miscellaneousMrpMarginCode?: string | null;
}

export interface QuotationLineItem {
  id?: number;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
  description?: string;
  /** Rate with the category's margin (per sq ft for a door), before GST; sent by the server. */
  rateWithMargin?: number | null;
  /** The line's amount with the category's margin, before GST; sent by the server. */
  amountWithMargin?: number | null;
}

// Accessory line item
export interface QuotationAccessory extends QuotationLineItem {
  accessoryId?: number;
  accessoryName?: string;
  brandName?: string;
  categoryName?: string;
  customItem?: boolean;
  customItemName?: string;
  imageUrl?: string;
  widthMm?: number;
  heightMm?: number;
  depthMm?: number;
  color?: string;
  materialCode?: string;
  kitchenId?: number; // Reference to quotation_kitchens
  // Elevation reference
  elevationId?: number;
  elevationName?: string;
}

// Cabinet line item
export interface QuotationCabinet extends QuotationLineItem {
  cabinetTypeId?: number;
  cabinetTypeName?: string;
  brandName?: string;
  materialName?: string;
  widthMm?: number;
  heightMm?: number;
  depthMm?: number;
  calculatedSqft?: number;
  marginAmount?: number;
  taxAmount?: number;
  cabinetFinish?: string;
  customDimensions?: boolean;
  kitchenId?: number; // Reference to quotation_kitchens
  // Material selection for sqft-based pricing
  materialId?: number;
  materialRate?: number;
  materialCalculationType?: string; // BOX_AREA or FACE_AREA
  // Lighting cost (Width mm × 2) — legacy, replaced by powder coating
  lightingCost?: number;
  // Accessories cost (BLUM standard accessories)
  accessoriesCost?: number;
  // Powder coating: box surface area × the cabinet type's per-sqft rate (server-computed)
  powderCoating?: boolean;
  powderCoatingCost?: number;
  powderCoatingRatePerSqft?: number;
  // Inner panel fields
  innerPanelTypeId?: number;
  innerPanelTypeName?: string;
  innerPanelRate?: number;
  innerPanelMultiplier?: number;
  innerPanelCost?: number;
  innerPanelQuantity?: number;
  // Elevation reference
  elevationId?: number;
  elevationName?: string;
  // Linked door reference (for edit modal restore)
  linkedDoor?: {
    doorTypeId: number;
    doorType?: any;
    widthMm: number;
    heightMm: number;
    quantity: number;
    faceArea?: number;
  };
}

// Door line item
export interface QuotationDoor extends QuotationLineItem {
  doorTypeId?: number;
  doorTypeName?: string;
  brandName?: string;
  material?: string;
  widthMm?: number;
  heightMm?: number;
  calculatedSqft?: number;
  marginAmount?: number;
  taxAmount?: number;
  doorFinish?: string;
  doorStyle?: string;
  customDimensions?: boolean;
  kitchenId?: number; // Reference to quotation_kitchens
  // Elevation reference
  elevationId?: number;
  elevationName?: string;
}

// Lighting line item
export interface QuotationLighting extends QuotationLineItem {
  itemType: 'LIGHT_PROFILE' | 'DRIVER' | 'CONNECTOR' | 'SENSOR' | 'CUSTOM';
  itemId: number;
  itemName?: string;
  unit?: string;
  specifications?: string;
  wattage?: number;
  profileType?: string;
  sensorType?: string;
  connectorType?: string;
  marginAmount?: number;
  taxAmount?: number;
  kitchenId?: number; // Reference to quotation_kitchens
}

// Other expense line item (custom or default like Transportation/Installation)
export interface QuotationOtherExpense {
  id?: number;
  name: string;
  amount: number;
  isDefault?: boolean; // true for Transportation/Installation
}

// Category totals
export interface CategoryTotals {
  base: number;
  margin: number;
  tax: number;
  final: number;
}

// Quotation totals
export interface QuotationTotals {
  subtotal: number;
  marginAmount: number;
  taxAmount: number;
  totalAmount: number;
  accessories: CategoryTotals;
  cabinets: CategoryTotals;
  doors: CategoryTotals;
  lighting: CategoryTotals;
}

// Main quotation interface
export interface Quotation extends MarginCodeFields {
  id?: number;
  customerId: number;
  customerName?: string;
  customerProjectTypes?: string[] | null;
  quotationNumber?: string;
  projectName?: string;
  
  // Pricing fields
  transportationPrice: number;
  installationPrice: number;
  marginPercentage: number;
  taxPercentage: number;
  // Category-specific margin percentages
  accessoriesMarginPercentage?: number;
  cabinetsMarginPercentage?: number;
  doorsMarginPercentage?: number;
  lightingMarginPercentage?: number;
  // Category-specific tax percentages
  accessoriesTaxPercentage?: number;
  cabinetsTaxPercentage?: number;
  doorsTaxPercentage?: number;
  lightingTaxPercentage?: number;
  // Miscellaneous (Other Expenses) margin & tax
  miscellaneousMarginPercentage?: number;
  miscellaneousTaxPercentage?: number;
  // Per-category MRP (list price) margin & tax
  accessoriesMrpMarginPercentage?: number;
  cabinetsMrpMarginPercentage?: number;
  doorsMrpMarginPercentage?: number;
  lightingMrpMarginPercentage?: number;
  accessoriesMrpTaxPercentage?: number;
  cabinetsMrpTaxPercentage?: number;
  doorsMrpTaxPercentage?: number;
  lightingMrpTaxPercentage?: number;
  miscellaneousMrpMarginPercentage?: number;
  miscellaneousMrpTaxPercentage?: number;
  subtotal: number;
  marginAmount: number;
  taxAmount: number;
  totalAmount: number;
  // MRP ("list price"): base prices + single common margin/tax. totalAmount is the Offer Price.
  mrpFinal?: number;

  // Category totals
  accessoriesBaseTotal: number;
  accessoriesMarginAmount: number;
  accessoriesTaxAmount: number;
  accessoriesFinalTotal: number;
  
  cabinetsBaseTotal: number;
  cabinetsMarginAmount: number;
  cabinetsTaxAmount: number;
  cabinetsFinalTotal: number;
  
  doorsBaseTotal: number;
  doorsMarginAmount: number;
  doorsTaxAmount: number;
  doorsFinalTotal: number;
  
  lightingBaseTotal: number;
  lightingMarginAmount: number;
  lightingTaxAmount: number;
  lightingFinalTotal: number;
  
  // Status and metadata
  status: QuotationStatus;
  validUntil?: string;
  notes?: string;
  termsConditions?: string;
  warrantyAndService?: string;
  createdBy?: string;
  approvedBy?: string;
  approvedAt?: string;
  createdAt?: string;
  updatedAt?: string;

  // Signature fields (Phase 6 integration)
  signedDocumentId?: number;
  signatureStatus?: 'PENDING' | 'SENT' | 'SIGNED' | 'REJECTED' | 'EXPIRED';
  quotationSignedAt?: string;

  // Signer information (from SignedDocument)
  signerName?: string;
  signerEmail?: string;
  signerPhone?: string;

  // Line items
  accessories?: QuotationAccessory[];
  cabinets?: QuotationCabinet[];
  doors?: QuotationDoor[];
  lighting?: QuotationLighting[];
  otherExpenses?: QuotationOtherExpense[];

  // Kitchens (multi-kitchen support)
  kitchens?: QuotationKitchen[];

  // Payment terms & important note
  importantNote?: string;
  paymentAcceptancePct?: number;
  paymentDeliveryPct?: number;
  paymentInstallationPct?: number;
}

// Quotation summary for list views
export interface QuotationSummary {
  id: number;
  quotationNumber: string;
  customerName: string;
  /** The customer's project types (KITCHEN, WARDROBE), shown as tags next to the name. */
  customerProjectTypes?: string[] | null;
  projectName?: string;
  totalAmount: number;
  status: QuotationStatus;
  validUntil?: string;
  createdAt: string;
  createdBy?: string;
  // Signature fields (Phase 6 integration)
  signatureStatus?: 'PENDING' | 'SENT' | 'SIGNED' | 'REJECTED' | 'EXPIRED';
  quotationSignedAt?: string;
  // Signer information (from SignedDocument)
  signerName?: string;
  signerEmail?: string;
  signerPhone?: string;
  // Folder / version info
  folderId?: number;
  versionNumber?: number;
  /** The latest version of a folder holding two or more versions (tagged "Latest"). */
  latestInFolder?: boolean;
}

// Folder grouping all versions of a quotation
export interface QuotationFolderSummary {
  id: number;
  name: string;
  customerId: number;
  customerName: string;
  /** The customer's project types (KITCHEN, WARDROBE), shown as tags next to the name. */
  customerProjectTypes?: string[] | null;
  versionCount: number;
  latestQuotationId?: number;
  latestQuotationNumber?: string;
  latestVersionNumber?: number;
  latestTotalAmount?: number;
  latestStatus?: QuotationStatus;
  latestCreatedAt?: string;
}

// Create quotation request
export interface CreateQuotationRequest extends MarginCodeFields {
  customerId: number;
  projectName?: string;
  // "Save as New": the quotation this one is a new version of (joins its folder)
  sourceQuotationId?: number;
  transportationPrice?: number;
  installationPrice?: number;
  marginPercentage?: number;
  taxPercentage?: number;
  // Per-category offer margin/tax
  accessoriesMarginPercentage?: number;
  cabinetsMarginPercentage?: number;
  doorsMarginPercentage?: number;
  lightingMarginPercentage?: number;
  accessoriesTaxPercentage?: number;
  cabinetsTaxPercentage?: number;
  doorsTaxPercentage?: number;
  lightingTaxPercentage?: number;
  miscellaneousMarginPercentage?: number;
  miscellaneousTaxPercentage?: number;
  // Per-category MRP (list price) margin/tax
  accessoriesMrpMarginPercentage?: number;
  cabinetsMrpMarginPercentage?: number;
  doorsMrpMarginPercentage?: number;
  lightingMrpMarginPercentage?: number;
  accessoriesMrpTaxPercentage?: number;
  cabinetsMrpTaxPercentage?: number;
  doorsMrpTaxPercentage?: number;
  lightingMrpTaxPercentage?: number;
  miscellaneousMrpMarginPercentage?: number;
  miscellaneousMrpTaxPercentage?: number;
  validUntil?: string;
  notes?: string;
  termsConditions?: string;
  accessories?: QuotationAccessory[];
  cabinets?: QuotationCabinet[];
  doors?: QuotationDoor[];
  lighting?: QuotationLighting[];
  otherExpenses?: QuotationOtherExpense[];

  // Kitchens (multi-kitchen support)
  kitchens?: QuotationKitchen[];

  // Payment terms & important note
  importantNote?: string;
  paymentAcceptancePct?: number;
  paymentDeliveryPct?: number;
  paymentInstallationPct?: number;
}

// Update quotation request
export interface UpdateQuotationRequest extends Partial<Quotation> {
  id: number;
}

// Quotation filters
export interface QuotationFilters {
  customerId?: number;
  status?: QuotationStatus;
  customerName?: string;
  customerProjectTypes?: string[] | null;
  fromDate?: string;
  toDate?: string;
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: 'asc' | 'desc';
  // Signature filter (Phase 6 integration)
  signatureStatus?: 'PENDING' | 'SENT' | 'SIGNED' | 'REJECTED' | 'EXPIRED';
}

// Alias for backward compatibility
export type QuotationListParams = QuotationFilters;

// Quotation statistics
export interface QuotationStatistics {
  totalQuotations: number;
  draftQuotations: number;
  sentQuotations: number;
  approvedQuotations: number;
  rejectedQuotations: number;
  revisedQuotations: number;
  totalValue: number;
  averageValue: number;
  conversionRate: number;
  quotationsByStatus: Record<QuotationStatus, number>;
  quotationsByMonth: Array<{
    month: string;
    count: number;
    value: number;
  }>;
}

// Paginated response
export interface PaginatedResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
  numberOfElements: number;
}

// API Response wrapper
export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T | null;
}

// Kitchen-related types
export interface QuotationKitchenPlanImage {
  id?: number;
  kitchenId?: number;
  customerPlanImageId?: number;
  designPhaseFileId?: number;
  imageName: string;
  imageUrl: string;
  imageOrder: number;
}

export interface QuotationKitchenScopeDetail {
  id?: number;
  kitchenId?: number;
  fieldName: string;
  fieldValue: string;
  fieldOrder: number;
}

// Predefined scope field names for quotations
export const SCOPE_FIELD_NAMES = [
  'Kitchen Shape',
  'Color and finish detail',
  'Carcass Material',
  'Shutter Material',
  'Handles',
  'Hardware',
  'Countertop',
  'Appliances',
  'Accessories',
  'Lights',
] as const;

export type ScopeFieldName = (typeof SCOPE_FIELD_NAMES)[number];

// Elevation interface
export interface QuotationElevation {
  id?: number;
  name: string;
  displayOrder: number;
  kitchenId?: number;
}

export interface QuotationKitchen {
  id?: number;
  quotationId?: number;
  kitchenName: string;
  kitchenOrder: number;
  transportationPrice: number;
  installationPrice: number;
  subtotal: number;
  marginAmount: number;
  taxAmount: number;
  totalAmount: number;
  // Category totals
  accessoriesBaseTotal: number;
  accessoriesMarginAmount: number;
  accessoriesTaxAmount: number;
  accessoriesFinalTotal: number;
  cabinetsBaseTotal: number;
  cabinetsMarginAmount: number;
  cabinetsTaxAmount: number;
  cabinetsFinalTotal: number;
  doorsBaseTotal: number;
  doorsMarginAmount: number;
  doorsTaxAmount: number;
  doorsFinalTotal: number;
  lightingBaseTotal: number;
  lightingMarginAmount: number;
  lightingTaxAmount: number;
  lightingFinalTotal: number;
  // Related data
  planImages?: QuotationKitchenPlanImage[];
  scopeDetails?: QuotationKitchenScopeDetail[];
  elevations?: QuotationElevation[];
  accessories?: QuotationAccessory[];
  cabinets?: QuotationCabinet[];
  doors?: QuotationDoor[];
  lighting?: QuotationLighting[];
  otherExpenses?: QuotationOtherExpense[];
}

export interface QuotationKitchenFormData {
  /**
   * Per-category totals as last computed BY THE SERVER (margin and tax already applied).
   * Carried through the form so the pricing panel can show a real figure to staff, who are
   * sent neither unit prices nor margins and so cannot derive them in the browser.
   */
  /** The kitchen total as computed by the server — the only correct figure for staff. */
  totalAmount?: number | null;
  /** The GST on the kitchen's products, as computed by the server. */
  taxAmount?: number | null;
  accessoriesFinalTotal?: number | null;
  cabinetsFinalTotal?: number | null;
  doorsFinalTotal?: number | null;
  lightingFinalTotal?: number | null;
  kitchenName: string;
  kitchenOrder: number;
  transportationPrice: number;
  installationPrice: number;
  scopeDetails: QuotationKitchenScopeDetail[];
  planImages: QuotationKitchenPlanImage[];
  elevations: QuotationElevation[];
  accessories: QuotationAccessory[];
  cabinets: QuotationCabinet[];
  doors: QuotationDoor[];
  lighting: QuotationLighting[];
  otherExpenses: QuotationOtherExpense[];
}

// Quotation form data for the builder
export interface QuotationFormData extends MarginCodeFields {
  customerId: number;
  projectName: string;
  transportationPrice: number;
  installationPrice: number;
  marginPercentage: number;
  taxPercentage: number;
  validUntil: string;
  notes: string;
  termsConditions: string;
  warrantyAndService: string;
  accessories: QuotationAccessory[];
  cabinets: QuotationCabinet[];
  doors: QuotationDoor[];
  lighting: QuotationLighting[];
  otherExpenses: QuotationOtherExpense[];
  kitchens?: QuotationKitchenFormData[];
  importantNote?: string;
  paymentAcceptancePct?: number;
  paymentDeliveryPct?: number;
  paymentInstallationPct?: number;
  // Category margin/tax percentages
  accessoriesMarginPercentage?: number;
  cabinetsMarginPercentage?: number;
  doorsMarginPercentage?: number;
  lightingMarginPercentage?: number;
  accessoriesTaxPercentage?: number;
  cabinetsTaxPercentage?: number;
  doorsTaxPercentage?: number;
  lightingTaxPercentage?: number;
  miscellaneousMarginPercentage?: number;
  miscellaneousTaxPercentage?: number;
  // Per-category MRP (list price) margin/tax percentages
  accessoriesMrpMarginPercentage?: number;
  cabinetsMrpMarginPercentage?: number;
  doorsMrpMarginPercentage?: number;
  lightingMrpMarginPercentage?: number;
  accessoriesMrpTaxPercentage?: number;
  cabinetsMrpTaxPercentage?: number;
  doorsMrpTaxPercentage?: number;
  lightingMrpTaxPercentage?: number;
  miscellaneousMrpMarginPercentage?: number;
  miscellaneousMrpTaxPercentage?: number;
}

// Quotation state
export interface QuotationState {
  quotations: QuotationSummary[];
  currentQuotation: Quotation | null;
  statistics: QuotationStatistics | null;
  filters: QuotationFilters;
  pagination: {
    page: number;
    size: number;
    totalElements: number;
    totalPages: number;
  };
  loading: {
    list: boolean;
    detail: boolean;
    create: boolean;
    update: boolean;
    delete: boolean;
    statistics: boolean;
  };
  error: string | null;
}
