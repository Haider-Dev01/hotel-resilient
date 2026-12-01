package com.soa.hotel.reservation;

import com.soa.hotel.chambre.Chambre;
import com.soa.hotel.chambre.ChambreRepository;
import com.soa.hotel.erreur.ConflitMetierException;
import com.soa.hotel.erreur.RessourceIntrouvableException;
import com.soa.hotel.reservation.dto.ReservationRequest;
import com.soa.hotel.reservation.dto.ReservationResponse;
import com.soa.hotel.reservation.dto.ReservationUpdateRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final ChambreRepository chambreRepository;

    public ReservationService(ReservationRepository reservationRepository, ChambreRepository chambreRepository) {
        this.reservationRepository = reservationRepository;
        this.chambreRepository = chambreRepository;
    }

    public ReservationResponse reserver(ReservationRequest request) {
        Chambre chambre = chargerChambre(request.chambreId());
        if (chambre.getQuantite() < request.quantite()) {
            throw new ConflitMetierException("Chambres insuffisantes");
        }
        chambre.setQuantite(chambre.getQuantite() - request.quantite());

        ReservationHotel reservation = new ReservationHotel();
        reservation.setChambre(chambre);
        reservation.setNomClient(request.nomClient());
        reservation.setQuantite(request.quantite());
        reservation.setDateArrivee(request.dateArrivee());
        reservation.setDateDepart(request.dateDepart());
        reservation.setStatut(StatutReservation.EN_ATTENTE);
        return ReservationMapper.toResponse(reservationRepository.save(reservation));
    }

    @Transactional(readOnly = true)
    public Page<ReservationResponse> lister(
            StatutReservation statut,
            String nomClient,
            UUID chambreId,
            Pageable pageable
    ) {
        Specification<ReservationHotel> spec = Specification
                .where(ReservationSpecifications.avecStatut(statut))
                .and(ReservationSpecifications.avecNomClient(nomClient))
                .and(ReservationSpecifications.avecChambreId(chambreId));
        return reservationRepository.findAll(spec, pageable).map(ReservationMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public ReservationResponse consulter(UUID id) {
        return ReservationMapper.toResponse(charger(id));
    }

    public ReservationResponse modifier(UUID id, ReservationUpdateRequest request) {
        ReservationHotel reservation = charger(id);
        if (reservation.getStatut() != StatutReservation.EN_ATTENTE) {
            throw new ConflitMetierException("Réservation non modifiable");
        }

        Chambre chambre = reservation.getChambre();
        int delta = request.quantite() - reservation.getQuantite();
        if (delta > 0 && chambre.getQuantite() < delta) {
            throw new ConflitMetierException("Chambres insuffisantes");
        }
        chambre.setQuantite(chambre.getQuantite() - delta);

        reservation.setQuantite(request.quantite());
        reservation.setDateArrivee(request.dateArrivee());
        reservation.setDateDepart(request.dateDepart());
        return ReservationMapper.toResponse(reservation);
    }

    public ReservationResponse annuler(UUID id) {
        ReservationHotel reservation = charger(id);
        if (reservation.getStatut() == StatutReservation.ANNULEE) {
            return ReservationMapper.toResponse(reservation);
        }
        if (!reservation.getStatut().peutAllerVers(StatutReservation.ANNULEE)) {
            throw new ConflitMetierException("Opération impossible dans ce statut");
        }
        Chambre chambre = reservation.getChambre();
        chambre.setQuantite(chambre.getQuantite() + reservation.getQuantite());
        reservation.setStatut(StatutReservation.ANNULEE);
        return ReservationMapper.toResponse(reservation);
    }

    public void supprimer(UUID id) {
        ReservationHotel reservation = charger(id);
        if (reservation.getStatut() != StatutReservation.ANNULEE) {
            throw new ConflitMetierException("Opération impossible dans ce statut");
        }
        reservationRepository.delete(reservation);
    }

    private ReservationHotel charger(UUID id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Ressource introuvable"));
    }

    private Chambre chargerChambre(UUID chambreId) {
        return chambreRepository.findById(chambreId)
                .orElseThrow(() -> new RessourceIntrouvableException("Ressource introuvable"));
    }
}
