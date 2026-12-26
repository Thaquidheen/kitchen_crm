package com.fleetmanagement.kitchencrmbackend.modules.design.dto;

import java.util.List;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A customer at Quotation Stage or later, with their design — or none, when it was never uploaded. */
@Getter
@Setter
@NoArgsConstructor
public class DesignLibraryRowDto {
    private Long customerId;
    private String customerName;
    /** The customer's project types (Kitchen, Wardrobe), shown as tags next to the name. */
    private List<Customer.ProjectType> customerProjectTypes;
    private String customerPlace;
    /** CustomerStatus name. */
    private String customerStatus;
    /** Null = no design saved for this customer. */
    private DesignJobDto design;
    /** One per project type the customer has a design for, Kitchen first. {@code design} is the first of them. */
    private List<DesignJobDto> designs;
}
