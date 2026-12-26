package com.fleetmanagement.kitchencrmbackend.modules.complaint.repository;

import com.fleetmanagement.kitchencrmbackend.modules.complaint.entity.ComplaintAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ComplaintAttachmentRepository extends JpaRepository<ComplaintAttachment, Long> {

    /** What a timeline shows of an attachment: everything but the bytes. */
    interface Meta {
        Long getId();

        Long getEntryId();

        String getKind();

        String getContentType();

        Integer getSizeBytes();

        Integer getSeconds();
    }

    /** Which complaint a file belongs to, without reading the file. */
    @Query("SELECT a.complaintId FROM ComplaintAttachment a WHERE a.id = :id")
    Optional<Long> findComplaintId(@Param("id") Long id);

    @Query("SELECT a.id AS id, a.entryId AS entryId, a.kind AS kind, a.contentType AS contentType, "
            + "a.sizeBytes AS sizeBytes, a.seconds AS seconds FROM ComplaintAttachment a "
            + "WHERE a.complaintId = :complaintId ORDER BY a.id")
    List<Meta> findMetaByComplaintId(@Param("complaintId") Long complaintId);
}
