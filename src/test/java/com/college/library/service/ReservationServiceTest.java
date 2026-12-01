package com.college.library.service;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.college.library.entity.Book;
import com.college.library.entity.Reservation;
import com.college.library.entity.ReservationStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.BookRepository;
import com.college.library.repository.ReservationRepository;
import com.college.library.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private ReservationService reservationService;

    @Test
    void reservationIsRejectedWhileCopiesAreAvailable() {
        User member = new User();
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        Book book = new Book();
        book.setTotalCopies(1);
        book.setAvailableCopies(1);
        when(userRepository.findById(3L)).thenReturn(Optional.of(member));
        when(bookRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(book));

        assertThrows(IllegalStateException.class, () -> reservationService.reserveBook(3L, 8L));

        verify(reservationRepository, never()).save(org.mockito.ArgumentMatchers.any(Reservation.class));
    }

    @Test
    void unavailableBookCanBeReservedByMember() {
        User member = member();
        Book book = book(0);
        when(userRepository.findById(3L)).thenReturn(Optional.of(member));
        when(bookRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(book));
        when(reservationRepository.existsByUserAndBookAndStatus(
                member, book, ReservationStatus.PENDING)).thenReturn(false);
        when(reservationRepository.save(org.mockito.ArgumentMatchers.any(Reservation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Reservation reservation = reservationService.reserveBook(3L, 8L);

        assertEquals(ReservationStatus.PENDING, reservation.getStatus());
        assertEquals(member, reservation.getUser());
        assertEquals(book, reservation.getBook());
    }

    @Test
    void onlyPendingReservationPreventsADuplicate() {
        User member = member();
        Book book = book(0);
        when(userRepository.findById(3L)).thenReturn(Optional.of(member));
        when(bookRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(book));
        when(reservationRepository.existsByUserAndBookAndStatus(
                member, book, ReservationStatus.PENDING)).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> reservationService.reserveBook(3L, 8L));

        verify(reservationRepository, never()).save(org.mockito.ArgumentMatchers.any(Reservation.class));
    }

    @Test
    void previouslyCancelledReservationDoesNotBlockAnotherReservation() {
        User member = member();
        Book book = book(0);
        when(userRepository.findById(3L)).thenReturn(Optional.of(member));
        when(bookRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(book));
        when(reservationRepository.existsByUserAndBookAndStatus(
                member, book, ReservationStatus.PENDING)).thenReturn(false);
        when(reservationRepository.save(org.mockito.ArgumentMatchers.any(Reservation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Reservation created = reservationService.reserveBook(3L, 8L);

        assertEquals(ReservationStatus.PENDING, created.getStatus());
        verify(reservationRepository).existsByUserAndBookAndStatus(
                member, book, ReservationStatus.PENDING);
    }

    @Test
    void pendingReservationCanTransitionToFulfilledOrCancelled() {
        Reservation fulfilled = pendingReservation();
        when(reservationRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(fulfilled));
        when(reservationRepository.save(fulfilled)).thenReturn(fulfilled);

        Reservation updated = reservationService.updateReservationStatus(9L, ReservationStatus.FULFILLED);

        assertEquals(ReservationStatus.FULFILLED, updated.getStatus());

        Reservation cancelled = pendingReservation();
        when(reservationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(cancelled));
        when(reservationRepository.save(cancelled)).thenReturn(cancelled);
        updated = reservationService.updateReservationStatus(10L, ReservationStatus.CANCELLED);
        assertEquals(ReservationStatus.CANCELLED, updated.getStatus());
    }

    @Test
    void invalidReservationTransitionsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> reservationService.updateReservationStatus(9L, ReservationStatus.PENDING));

        Reservation fulfilled = pendingReservation();
        fulfilled.setStatus(ReservationStatus.FULFILLED);
        when(reservationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(fulfilled));

        assertThrows(IllegalStateException.class,
                () -> reservationService.updateReservationStatus(10L, ReservationStatus.CANCELLED));
    }

    private static User member() {
        User member = new User();
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        return member;
    }

    private static Book book(int availableCopies) {
        Book book = new Book();
        book.setId(8L);
        book.setTotalCopies(1);
        book.setAvailableCopies(availableCopies);
        return book;
    }

    private static Reservation pendingReservation() {
        Reservation reservation = new Reservation();
        reservation.setStatus(ReservationStatus.PENDING);
        return reservation;
    }
}
