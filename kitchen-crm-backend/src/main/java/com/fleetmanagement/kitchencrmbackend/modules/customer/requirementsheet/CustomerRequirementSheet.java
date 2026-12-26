package com.fleetmanagement.kitchencrmbackend.modules.customer.requirementsheet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One of a customer's requirement sheets (V177): a kitchen or a wardrobe, with its name. The first
 * kitchen sheet needs no row (its answers have no prefix); one is kept only to hold a name given to it.
 */
@Entity
@Table(name = "customer_requirement_sheets")
@Getter
@Setter
@NoArgsConstructor
public class CustomerRequirementSheet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "kind", nullable = false, length = 16)
    private String kind;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "position", nullable = false)
    private Integer position = 0;

    @Column(name = "legacy", nullable = false)
    private Boolean legacy = false;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
