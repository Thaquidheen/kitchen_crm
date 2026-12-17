/**
 * Customers feature types
 */

import type { PaginatedResponse } from '../../types/common.types';

// Customer Status as per backend enum
export type CustomerStatus =
  | 'LEAD'
  | 'POTENTIAL'
  | 'DESIGN_STAGE'
  | 'QUOTE_GIVEN'
  | 'FOLLOW_UP'
  | 'NEGOTIATIONS'
  | 'CONFIRMED'
  | 'LOST';

/**
 * One person in a customer's project network. ARCHITECT/BUILDER link an Architects-module
 * record (the architect* fields are a read-only projection of it); REFERRAL carries free text.
 */
export interface ProjectNetworkMember {
  id?: number;
  memberType: ProjectNetworkMemberType;
  architectId?: number;
  architectName?: string;
  architectFirm?: string;
  architectContact?: string;
  architectPartnerType?: 'ARCHITECT' | 'BUILDER';
  referralName?: string;
  referralContact?: string;
  referralLocation?: string;
  referralDesignation?: string;
  referralFirm?: string;
  referralEmail?: string;
  sortOrder?: number;
}

export type ProjectNetworkMemberType = 'ARCHITECT' | 'BUILDER' | 'REFERRAL';

/**
 * The channel a customer arrived through — one value per customer, independent of the project
 * network. 'MANUAL' and 'BUILDER_REFERRAL' are legacy spellings kept so old records type-check.
 */
export type LeadSourceType =
  | 'NONE'
  | 'ARCHITECT'
  | 'BUILDER'
  | 'MANUAL'
  | 'ONLINE'
  | 'WALK_IN'
  | 'SCOUTING'
  | 'BUILDER_REFERRAL'
  | 'MANUAL_REFERRAL'
  | 'CONSULTED';

/** What is being made for the customer. */
export type ProjectType = 'KITCHEN' | 'WARDROBE';
/** The list filter: has a kitchen / has wardrobes (alone or with the other), both, or nothing set. */
export type ProjectTypeFilter = 'KITCHEN' | 'WARDROBE' | 'BOTH' | 'NONE';

export interface Customer {
  id: number;
  name: string;
  email?: string;
  contact?: string;
  address?: string;
  kitchenTypes?: string;
  /** Kitchen, Wardrobe or both; empty on a customer added before project types. */
  projectTypes?: ProjectType[];
  // Sales-tracker fields
  sqft?: string;
  place?: string;
  contactPerson?: string;
  followUpNotes?: string;
  status: CustomerStatus;
  /** Starred by the team: a priority customer, kept at the top of the list. */
  highlighted?: boolean;
  /** The channel they arrived through. Read through customerLeadSource(), never directly. */
  leadSourceType?: LeadSourceType;
  /** Who is on the project. Read through customerProjectNetwork(), never directly. */
  projectNetwork?: ProjectNetworkMember[];
  /** @deprecated pre-V95 name for projectNetwork; still sent by the backend for one release. */
  leadSources?: ProjectNetworkMember[];
  // Legacy flat referrer fields, still emitted by the backend for records saved before V92.
  architectId?: number;
  architectName?: string;
  manualLeadName?: string;
  manualLeadContact?: string;
  referralName?: string;
  referralContact?: string;
  referralLocation?: string;
  referralDesignation?: string;
  referralFirm?: string;
  referralEmail?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface CustomerCreate {
  name: string;
  email?: string;
  contact?: string;
  address?: string;
  kitchenTypes?: string;
  /** Required: at least one. */
  projectTypes: ProjectType[];
  // Sales-tracker fields
  sqft?: string;
  place?: string;
  contactPerson?: string;
  followUpNotes?: string;
  status?: CustomerStatus;
  leadSourceType?: LeadSourceType;
  projectNetwork?: ProjectNetworkMember[];
  // Legacy fields, still accepted by the backend.
  architectId?: number;
  manualLeadName?: string;
  manualLeadContact?: string;
  referralName?: string;
  referralContact?: string;
  referralLocation?: string;
  referralDesignation?: string;
  referralFirm?: string;
  referralEmail?: string;
}

export type CustomerUpdate = Partial<Omit<Customer, 'id'>> & { id: number };

export interface CustomerListParams {
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: 'asc' | 'desc';
  // Free-text search across name/email/phone/address/kitchen-types/referrer
  search?: string;
  name?: string;
  email?: string;
  status?: CustomerStatus;
  leadSourceType?: LeadSourceType;
  address?: string;
  kitchenTypes?: string;
  projectType?: ProjectTypeFilter;
  createdFrom?: string; // YYYY-MM-DD
  createdTo?: string;   // YYYY-MM-DD
  /** Only starred customers. */
  highlighted?: boolean;
}

export interface CustomerStatistics {
  total: number;
  lead?: number;
  potential?: number;
  design_stage?: number;
  quote_given?: number;
  follow_up?: number;
  negotiations?: number;
  confirmed?: number;
  lost?: number;
  [key: string]: number | undefined;
}

// Pipeline
export interface PipelineStage {
  stage: string; // e.g., "CONTACTED", "QUALIFIED", etc.
  status: 'PENDING' | 'IN_PROGRESS' | 'COMPLETED';
  notes?: string;
  updatedAt?: string;
}

export interface PipelineDto {
  customerId: number;
  stages: PipelineStage[];
  currentStage?: string;
  updatedBy?: string;
  updatedAt?: string;
}

// Workflow History
export interface WorkflowHistoryDto {
  id: number;
  customerId: number;
  /** Null on the customer-created row, which has no prior state. */
  previousState: string | null;
  newState: string;
  changedBy: string;
  changeReason?: string;
  timestamp: string;
}

export type CustomersPage = PaginatedResponse<Customer>;

// Customer Requirements
export interface CustomerRequirements {
  id?: number;
  customerId: number;
  
  // 1. Cabinet Type (2 fields)
  cabinetWpc?: boolean;
  cabinetSs?: boolean;
  
  // 2. Door Material (2 fields)
  doorWpc?: boolean;
  doorSs?: boolean;
  
  // 3. Finish Options (5 fields)
  finishGlax?: boolean;
  finishCeramic?: boolean;
  finishGlass?: boolean;
  finishPu?: boolean;
  finishLaminate?: boolean;
  
  // 4. Layout Options (7 fields)
  layoutLShape?: boolean;
  layoutUShape?: boolean;
  layoutCShape?: boolean;
  layoutGShape?: boolean;
  layoutIsland?: boolean;
  layoutLinear?: boolean;
  layoutParallel?: boolean;
  
  // 5. Design Features (4 fields)
  designIsland?: boolean;
  designBreakfast?: boolean;
  designBarUnit?: boolean;
  designPantryUnit?: boolean;
  
  // 6. Cabinets and Storage (4 fields)
  cabinetTallUnits?: boolean;
  cabinetBaseUnits?: boolean;
  cabinetWallUnits?: boolean;
  cabinetLoftUnits?: boolean;
  
  // 7. Base Units (4 fields)
  baseDrawers?: boolean;
  baseHingeDoors?: boolean;
  basePullouts?: boolean;
  baseWickerBasket?: boolean;
  
  // 8. Wall Unit Options (6 fields)
  wallUnitImove?: boolean;
  wallHingeDoors?: boolean;
  wallBifoldLiftup?: boolean;
  wallBifoldMotorised?: boolean;
  wallFlapup?: boolean;
  wallRollingShutter?: boolean;
  
  // 9. Tall Unit Options (4 fields)
  tallUnitPantryPullout?: boolean;
  lavidoPullout?: boolean;
  tallUnitSsShelves?: boolean;
  tallUnitGlassShelf?: boolean;
  
  // 10. Handles (6 fields)
  handleG?: boolean;
  handleJ?: boolean;
  handleGola?: boolean;
  handleLipProfile?: boolean;
  handleExposeHandless?: boolean;
  inbuiltHandles?: boolean;
  
  // 11. Handle Colors (4 fields)
  handleColorRoseGold?: boolean;
  handleColorSilver?: boolean;
  handleColorGold?: boolean;
  handleColorBlack?: boolean;
  
  // 12. Lighting (1 field)
  profileLights?: boolean;
  
  // 13. Ovens (2 fields)
  ovenBuiltIn?: boolean;
  ovenFreeStanding?: boolean;
  
  // 14. Refrigerators (2 fields)
  refrigeratorBuiltIn?: boolean;
  refrigeratorFreeStanding?: boolean;
  
  // 15. Dishwashers (2 fields)
  dishwasherBuiltIn?: boolean;
  dishwasherFreeStanding?: boolean;
  
  // 16. Coffee Makers (2 fields)
  coffeeMakerBuiltIn?: boolean;
  coffeeMakerFreeStanding?: boolean;
  
  // 17. Cook Tops (3 fields)
  cookTop90?: boolean;
  cookTop60?: boolean;
  cookTop120?: boolean;
  
  // 18. Sinks and Faucets (4 fields)
  sinkDoubleBowl?: boolean;
  sinkSingleBowl?: boolean;
  sinkDoubleWithDrain?: boolean;
  sinkMultifunction?: boolean;
  
  // 19. Sinks and Faucets Base Unit (6 fields)
  sinkBaseDrawers?: boolean;
  sinkBaseDoors?: boolean;
  sinkBaseWasteBin?: boolean;
  sinkBaseDetergentHolder?: boolean;
  sinkBaseDetergentPullouts?: boolean;
  sinkBaseWastebinPullout?: boolean;
  
  // 20. Corner Solutions (3 fields)
  cornerSolutionLemans?: boolean;
  cornerSolutionMagicCorner?: boolean;
  cornerSolutionShelves?: boolean;
  
  // 21. Built-in Sinks (2 fields)
  builtInSinkOverCounter?: boolean;
  builtInSinkUnderCounter?: boolean;
  
  // 22. Countertops (3 fields)
  countertopQuartz?: boolean;
  countertopGranite?: boolean;
  countertopTiles?: boolean;
  
  // 23. Timeline (3 fields)
  timeline4560Days?: boolean;
  timeline6090Days?: boolean;
  timelineAbove90Days?: boolean;
  
  // 24. Text Fields (3 fields)
  aestheticsAndColors?: string;
  interiorDesigner?: string;
  comments?: string;
  
  // Audit fields
  createdAt?: string;
  updatedAt?: string;
}

export type CustomerRequirementsCreate = Omit<CustomerRequirements, 'id' | 'customerId' | 'createdAt' | 'updatedAt'>;
export type CustomerRequirementsUpdate = Omit<CustomerRequirements, 'id' | 'customerId' | 'createdAt' | 'updatedAt'>;


