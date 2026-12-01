package com.soa.hotel.chambre;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface ChambreRepository extends JpaRepository<Chambre, UUID>, JpaSpecificationExecutor<Chambre> {
}
