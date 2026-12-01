package com.soa.hotel.reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<ReservationHotel, UUID>, JpaSpecificationExecutor<ReservationHotel> {

    boolean existsByChambreIdAndStatutIn(UUID chambreId, Collection<StatutReservation> statuts);
}
