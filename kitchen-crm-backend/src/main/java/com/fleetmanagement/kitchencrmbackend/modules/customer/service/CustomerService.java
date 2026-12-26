package com.fleetmanagement.kitchencrmbackend.modules.customer.service;

import com.fleetmanagement.kitchencrmbackend.modules.customer.dto.*;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Map;

public interface CustomerService {
    /** The same list, only starred customers when {@code starredOnly}. */
    ApiResponse<Page<CustomerDto>> getAllCustomers(String search, String name, String email,
                                                   Customer.CustomerStatus status,
                                                   Customer.LeadSourceType leadSourceType,
                                                   String address, String kitchenTypes, String projectType,
                                                   LocalDateTime createdFrom, LocalDateTime createdTo,
                                                   boolean starredOnly, Pageable pageable);

    /** Star or unstar a customer. */
    ApiResponse<CustomerDto> setHighlighted(Long id, boolean highlighted);

    ApiResponse<Page<CustomerDto>> getAllCustomers(String search, String name, String email,
                                                   Customer.CustomerStatus status,
                                                   Customer.LeadSourceType leadSourceType,
                                                   String address, String kitchenTypes, String projectType,
                                                   LocalDateTime createdFrom, LocalDateTime createdTo,
                                                   Pageable pageable);
    ApiResponse<CustomerDto> getCustomerById(Long id);
    /**
     * @param mayChooseStage the creator may put the new customer straight into a stage; without it
     *                       the customer always starts as a Lead
     */
    ApiResponse<CustomerDto> createCustomer(CustomerCreateDto customerCreateDto, String createdBy,
                                            boolean mayChooseStage);
    ApiResponse<CustomerDto> updateCustomer(Long id, CustomerDto customerDto, String updatedBy);
    ApiResponse<String> deleteCustomer(Long id);
    ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus, String changedBy, String reason);

    /**
     * Status change that, when an admin moves a customer to DESIGN_STAGE, assigns the design to a
     * Designer-type staff member (required unless the customer already has a live design job with a
     * designer). Nobody else chooses a designer: the customer waits for the admin to assign one.
     *
     * @param changedByAdmin the caller is a super admin
     */
    ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus, String changedBy, String reason,
                                             Long designerId, java.time.LocalDate designDueDate, String designPriority,
                                             Long changedByUserId, boolean changedByAdmin);

    /**
     * The same, and the customer's quotations follow the stage: Confirmed approves one completed
     * quotation ({@code approveQuotationId}, or the newest when null), Lost cancels the open ones.
     */
    ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus, String changedBy, String reason,
                                             Long designerId, java.time.LocalDate designDueDate, String designPriority,
                                             Long changedByUserId, boolean changedByAdmin, Long approveQuotationId);

    /**
     * The same with a second designer choice for a customer with Kitchen and Wardrobe: the first
     * ({@code designerId} …) is for the kitchen design (or a customer's only design), the
     * {@code wardrobe…} ones for the wardrobe design.
     */
    ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus, String changedBy, String reason,
                                             Long designerId, java.time.LocalDate designDueDate, String designPriority,
                                             Long wardrobeDesignerId, java.time.LocalDate wardrobeDesignDueDate,
                                             String wardrobeDesignPriority, Long changedByUserId, boolean changedByAdmin,
                                             Long approveQuotationId);
    /** How many customers in each stage; only those matching the project-type filter word when one is given. */
    ApiResponse<Map<String, Long>> getCustomerStatistics(String projectType);
}