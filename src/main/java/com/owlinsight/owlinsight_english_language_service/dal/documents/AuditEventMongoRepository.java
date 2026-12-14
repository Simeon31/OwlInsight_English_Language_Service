package com.owlinsight.owlinsight_english_language_service.dal.documents;

import org.springframework.data.repository.Repository;

/** Deliberately offers insert only, not the usual save and delete methods: audit events never change. */
public interface AuditEventMongoRepository extends Repository<AuditEventDocument, String> {
    AuditEventDocument insert(AuditEventDocument event);
}
