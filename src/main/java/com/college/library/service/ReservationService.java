package com.college.library.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.college.library.entity.Book;
import com.college.library.entity.Reservation;
import com.college.library.entity.ReservationStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.BookRepository;
import com.college.library.repository.ReservationRepository;
import com.college.library.repository.UserRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final BookRepository bookRepository;

    public ReservationService(
            ReservationRepository reservationRepository,
            UserRepository userRepository,
            BookRepository bookRepository
    ) {
        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
        this.bookRepository = bookRepository;
    }

    @Transactional
    public Reservation reserveBook(Long userId, Long bookId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id " + userId + "."));
        if (!user.isActive()) {
            throw new IllegalStateException("Inactive users cannot reserve books.");
        }
        if (user.getRole() != UserRole.MEMBER) {
            throw new IllegalArgumentException("Only members can reserve books.");
        }

        Book book = getBookForUpdate(bookId);
        if (book.getTotalCopies() < 0
                || book.getAvailableCopies() < 0
                || book.getAvailableCopies() > book.getTotalCopies()) {
            throw new IllegalStateException("The book's stored copy counts are inconsistent.");
        }
        if (book.getAvailableCopies() > 0) {
            throw new IllegalStateException("A book can only be reserved when no copies are available.");
        }
        if (reservationRepository.existsByUserAndBookAndStatus(
                user, book, ReservationStatus.PENDING)) {
            throw new IllegalStateException("The member already has an active reservation for this book.");
        }

        Reservation reservation = new Reservation();
        reservation.setUser(user);
        reservation.setBook(book);
        reservation.setReservationDate(LocalDateTime.now());
        reservation.setStatus(ReservationStatus.PENDING);
        return reservationRepository.save(reservation);
    }

    @Transactional
    public Reservation updateReservationStatus(Long reservationId, ReservationStatus newStatus) {
        if (newStatus != ReservationStatus.FULFILLED && newStatus != ReservationStatus.CANCELLED) {
            throw new IllegalArgumentException("A pending reservation can only be fulfilled or cancelled.");
        }

        Reservation reservation = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Reservation not found with id " + reservationId + "."));
        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new IllegalStateException("Only pending reservations can change status.");
        }

        reservation.setStatus(newStatus);
        return reservationRepository.save(reservation);
    }

    @Transactional(readOnly = true)
    public List<Reservation> listReservations() {
        return reservationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Reservation> findReservationsByUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id " + userId + "."));
        return reservationRepository.findByUser(user);
    }

    @Transactional(readOnly = true)
    public List<Reservation> findReservationsByBook(Long bookId) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new EntityNotFoundException("Book not found with id " + bookId + "."));
        return reservationRepository.findByBook(book);
    }

    @Transactional(readOnly = true)
    public List<Reservation> findReservationsByStatus(ReservationStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Reservation status is required.");
        }
        return reservationRepository.findByStatus(status);
    }

    private Book getBookForUpdate(Long id) {
        return bookRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Book not found with id " + id + "."));
    }
}
