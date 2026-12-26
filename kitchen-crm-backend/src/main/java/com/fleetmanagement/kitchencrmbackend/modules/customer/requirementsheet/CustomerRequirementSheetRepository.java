package com.fleetmanagement.kitchencrmbackend.modules.customer.requirementsheet;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustomerRequirementSheetRepository extends JpaRepository<CustomerRequirementSheet, Long> {

    List<CustomerRequirementSheet> findByCustomerIdOrderByPositionAscIdAsc(Long customerId);
}
