package com.fleetmanagement.kitchencrmbackend.modules.quotation.dto;

import java.util.List;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import com.fleetmanagement.kitchencrmbackend.modules.quotation.entity.Quotation;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class QuotationSummaryDto {
    private Long id;
    private String quotationNumber;
    private String customerName;
    /** The customer's project types (Kitchen, Wardrobe), shown as tags next to the name. */
    private List<Customer.ProjectType> customerProjectTypes;
    private String projectName;
    private BigDecimal totalAmount;
    private Quotation.QuotationStatus status;
    private LocalDate validUntil;
    private LocalDateTime createdAt;
    private String createdBy;
    private Long folderId;
    private Integer versionNumber;
    // The latest version of a folder that holds two or more versions (the lists' "Latest" tag);
    // the same quotation as the folder's "Latest Amount". Read-only, set by the service.
    private boolean latestInFolder;
}