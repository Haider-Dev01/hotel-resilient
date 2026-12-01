package com.soa.hotel.chambre;

import com.soa.hotel.chambre.dto.ChambreRequest;
import com.soa.hotel.erreur.ConflitMetierException;
import com.soa.hotel.erreur.RessourceIntrouvableException;
import com.soa.hotel.reservation.ReservationRepository;
import com.soa.hotel.reservation.StatutReservation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.UUID;

@Service
@Transactional
public class ChambreService {

    private static final EnumSet<StatutReservation> STATUTS_ACTIFS =
            EnumSet.of(StatutReservation.EN_ATTENTE, StatutReservation.CONFIRMEE);

    private final ChambreRepository chambreRepository;
    private final ReservationRepository reservationRepository;

    public ChambreService(ChambreRepository chambreRepository, ReservationRepository reservationRepository) {
        this.chambreRepository = chambreRepository;
        this.reservationRepository = reservationRepository;
    }

    public Chambre creer(ChambreRequest request) {
        Chambre chambre = new Chambre();
        appliquer(chambre, request);
        return chambreRepository.save(chambre);
    }

    @Transactional(readOnly = true)
    public Page<Chambre> lister(TypeChambre type, BigDecimal prixMax, Pageable pageable) {
        Specification<Chambre> spec = Specification
                .where(ChambreSpecifications.avecType(type))
                .and(ChambreSpecifications.avecPrixMax(prixMax));
        return chambreRepository.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public Chambre consulter(UUID id) {
        return chambreRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Ressource introuvable"));
    }

    public Chambre modifier(UUID id, ChambreRequest request) {
        Chambre chambre = consulter(id);
        appliquer(chambre, request);
        return chambreRepository.save(chambre);
    }

    public void supprimer(UUID id) {
        Chambre chambre = consulter(id);
        if (reservationRepository.existsByChambreIdAndStatutIn(chambre.getId(), STATUTS_ACTIFS)) {
            throw new ConflitMetierException("Chambre encore réservée");
        }
        chambreRepository.delete(chambre);
    }

    private void appliquer(Chambre chambre, ChambreRequest request) {
        chambre.setNumeroChambre(request.numeroChambre());
        chambre.setTypeChambre(request.typeChambre());
        chambre.setPrixNuit(request.prixNuit());
        chambre.setQuantite(request.quantite());
    }
}
