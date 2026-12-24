package com.fleetmanagement.kitchencrmbackend.modules.ticket.repository;

import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.TicketAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TicketAttachmentRepository extends JpaRepository<TicketAttachment, Long> {

    /** What a timeline shows of an attachment: everything but the bytes. */
    interface Meta {
        Long getId();

        Long getEntryId();

        String getKind();

        String getContentType();

        Integer getSizeBytes();

        Integer getSeconds();
    }

    /** Which ticket a file belongs to, without reading the file. */
    @Query("SELECT a.ticketId FROM TicketAttachment a WHERE a.id = :id")
    java.util.Optional<Long> findTicketId(@Param("id") Long id);

    @Query("SELECT a.id AS id, a.entryId AS entryId, a.kind AS kind, a.contentType AS contentType, "
            + "a.sizeBytes AS sizeBytes, a.seconds AS seconds FROM TicketAttachment a "
            + "WHERE a.ticketId = :ticketId ORDER BY a.id")
    List<Meta> findMetaByTicketId(@Param("ticketId") Long ticketId);
}
