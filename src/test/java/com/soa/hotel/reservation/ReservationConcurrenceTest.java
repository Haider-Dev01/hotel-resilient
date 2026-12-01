package com.soa.hotel.reservation;

import com.soa.hotel.chambre.Chambre;
import com.soa.hotel.chambre.ChambreRepository;
import com.soa.hotel.chambre.ChambreService;
import com.soa.hotel.chambre.TypeChambre;
import com.soa.hotel.chambre.dto.ChambreRequest;
import com.soa.hotel.erreur.ConflitMetierException;
import com.soa.hotel.reservation.dto.ReservationRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ReservationConcurrenceTest {

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ChambreService chambreService;

    @Autowired
    private ChambreRepository chambreRepository;

    @Test
    void deuxClientsSurLaDerniereChambre() throws Exception {
        String numero = "C" + UUID.randomUUID().toString().substring(0, 8);
        Chambre chambre = chambreService.creer(
                new ChambreRequest(numero, TypeChambre.SIMPLE, new BigDecimal("80.00"), 1)
        );
        UUID chambreId = chambre.getId();

        ReservationRequest demande = new ReservationRequest(
                chambreId,
                "Concurrent",
                1,
                LocalDate.now().plusDays(1),
                LocalDate.now().plusDays(3)
        );

        CountDownLatch pret = new CountDownLatch(2);
        CountDownLatch demarrer = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<Resultat> f1 = pool.submit(() -> reserver(demande, pret, demarrer));
            Future<Resultat> f2 = pool.submit(() -> reserver(demande, pret, demarrer));
            assertTrue(pret.await(10, TimeUnit.SECONDS));
            demarrer.countDown();

            Resultat r1 = f1.get(15, TimeUnit.SECONDS);
            Resultat r2 = f2.get(15, TimeUnit.SECONDS);

            long succes = java.util.stream.Stream.of(r1, r2).filter(Resultat::succes).count();
            long echecs = java.util.stream.Stream.of(r1, r2).filter(r -> !r.succes()).count();
            assertEquals(1, succes);
            assertEquals(1, echecs);

            Resultat echec = r1.succes() ? r2 : r1;
            assertTrue(
                    estConcurrence(echec.exception()),
                    "Échec inattendu : " + echec.exception()
            );

            Chambre apres = chambreRepository.findById(chambreId).orElseThrow();
            assertEquals(0, apres.getQuantite());
            assertTrue(apres.getQuantite() >= 0);

            System.out.println("CONCURRENCE succès=" + (r1.succes() ? "thread1" : "thread2")
                    + " échec=" + echec.exception().getClass().getSimpleName()
                    + " message=" + echec.exception().getMessage());
        } finally {
            pool.shutdownNow();
        }
    }

    private Resultat reserver(ReservationRequest demande, CountDownLatch pret, CountDownLatch demarrer) {
        pret.countDown();
        try {
            demarrer.await(10, TimeUnit.SECONDS);
            reservationService.reserver(demande);
            return new Resultat(true, null);
        } catch (Exception ex) {
            return new Resultat(false, unwrap(ex));
        }
    }

    private static Throwable unwrap(Throwable ex) {
        Throwable current = ex;
        while (current.getCause() != null && current.getCause() != current) {
            if (estConcurrence(current)) {
                return current;
            }
            current = current.getCause();
        }
        return current;
    }

    private static boolean estConcurrence(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof ObjectOptimisticLockingFailureException
                    || current instanceof ConflitMetierException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private record Resultat(boolean succes, Throwable exception) {
    }
}
