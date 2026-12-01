package com.soa.hotel.journal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface JournalRepository extends JpaRepository<JournalErreur, UUID>, JpaSpecificationExecutor<JournalErreur> {
}
