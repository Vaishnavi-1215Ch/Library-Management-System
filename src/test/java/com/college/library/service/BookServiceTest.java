package com.college.library.service;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.college.library.entity.Book;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.Reservation;
import com.college.library.repository.BookRepository;
import com.college.library.repository.IssueRecordRepository;
import com.college.library.repository.ReservationRepository;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    private BookRepository bookRepository;

    @Mock
    private IssueRecordRepository issueRecordRepository;

    @Mock
    private ReservationRepository reservationRepository;

    @InjectMocks
    private BookService bookService;

    @Test
    void updateCannotReduceCopiesBelowCurrentlyIssuedCount() {
        Book existingBook = book(7L, 5, 2);
        Book update = book(null, 2, 1);
        when(bookRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(existingBook));
        when(bookRepository.findByIsbn("123")).thenReturn(Optional.of(existingBook));

        assertThrows(IllegalArgumentException.class, () -> bookService.updateBookDetails(7L, update));

        verify(bookRepository, never()).save(existingBook);
    }

    @Test
    void deletionIsBlockedWhenIssueHistoryExists() {
        Book existingBook = book(7L, 1, 1);
        when(bookRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(existingBook));
        when(issueRecordRepository.findByBook(existingBook)).thenReturn(List.of(new IssueRecord()));

        assertThrows(IllegalStateException.class, () -> bookService.deleteBook(7L));

        verify(bookRepository, never()).delete(existingBook);
    }

    @Test
    void newBookMustStartWithAllCopiesAvailable() {
        Book newBook = book(null, 5, 3);

        assertThrows(IllegalArgumentException.class, () -> bookService.addBook(newBook));

        verify(bookRepository, never()).save(newBook);
    }

    @Test
    void addingBookPersistsValidInventory() {
        Book newBook = book(null, 4, 4);
        when(bookRepository.findByIsbn("123")).thenReturn(Optional.empty());
        when(bookRepository.save(any(Book.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Book added = bookService.addBook(newBook);

        assertEquals(4, added.getTotalCopies());
        assertEquals(4, added.getAvailableCopies());
        verify(bookRepository).save(any(Book.class));
    }

    @Test
    void updatePreservesIssuedCopyCount() {
        Book existing = book(7L, 4, 1);
        Book update = book(null, 5, 5);
        when(bookRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(existing));
        when(bookRepository.findByIsbn("123")).thenReturn(Optional.of(existing));
        when(bookRepository.save(existing)).thenReturn(existing);

        Book updated = bookService.updateBookDetails(7L, update);

        assertEquals(5, updated.getTotalCopies());
        assertEquals(2, updated.getAvailableCopies());
    }

    @Test
    void deletingBookWithoutHistorySucceeds() {
        Book existing = book(7L, 2, 2);
        when(bookRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(existing));
        when(issueRecordRepository.findByBook(existing)).thenReturn(List.of());
        when(reservationRepository.findByBook(existing)).thenReturn(List.of());

        bookService.deleteBook(7L);

        verify(bookRepository).delete(existing);
    }

    @Test
    void deletionIsBlockedWhenReservationHistoryExists() {
        Book existing = book(7L, 1, 1);
        when(bookRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(existing));
        when(issueRecordRepository.findByBook(existing)).thenReturn(List.of());
        when(reservationRepository.findByBook(existing)).thenReturn(List.of(new Reservation()));

        assertThrows(IllegalStateException.class, () -> bookService.deleteBook(7L));

        verify(bookRepository, never()).delete(existing);
    }

    @Test
    void invalidCopyCountsAreRejected() {
        Book invalid = book(null, 2, 3);

        assertThrows(IllegalArgumentException.class, () -> bookService.addBook(invalid));

        verify(bookRepository, never()).save(invalid);
    }

    private static Book book(Long id, int totalCopies, int availableCopies) {
        Book book = new Book();
        book.setId(id);
        book.setTitle("Example");
        book.setAuthor("Author");
        book.setIsbn("123");
        book.setTotalCopies(totalCopies);
        book.setAvailableCopies(availableCopies);
        return book;
    }
}
