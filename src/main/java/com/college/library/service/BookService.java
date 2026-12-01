package com.college.library.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.college.library.entity.Book;
import com.college.library.repository.BookRepository;
import com.college.library.repository.IssueRecordRepository;
import com.college.library.repository.ReservationRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
public class BookService {

    private final BookRepository bookRepository;
    private final IssueRecordRepository issueRecordRepository;
    private final ReservationRepository reservationRepository;

    public BookService(
            BookRepository bookRepository,
            IssueRecordRepository issueRecordRepository,
            ReservationRepository reservationRepository
    ) {
        this.bookRepository = bookRepository;
        this.issueRecordRepository = issueRecordRepository;
        this.reservationRepository = reservationRepository;
    }

    @Transactional
    public Book addBook(Book bookDetails) {
        validateBookDetails(bookDetails);
        validateCopyCounts(bookDetails.getTotalCopies(), bookDetails.getAvailableCopies());
        if (bookDetails.getAvailableCopies() != bookDetails.getTotalCopies()) {
            throw new IllegalArgumentException("All copies of a new book must be available initially.");
        }
        if (bookRepository.findByIsbn(bookDetails.getIsbn()).isPresent()) {
            throw new IllegalStateException("A book with this ISBN already exists.");
        }

        Book book = new Book();
        copyBookDetails(bookDetails, book);
        book.setAvailableCopies(bookDetails.getAvailableCopies());
        book.setTotalCopies(bookDetails.getTotalCopies());
        return bookRepository.save(book);
    }

    @Transactional
    public Book updateBookDetails(Long id, Book updatedDetails) {
        validateBookDetails(updatedDetails);
        if (updatedDetails.getTotalCopies() < 0) {
            throw new IllegalArgumentException("Total copies cannot be negative.");
        }
        Book book = getBookForUpdate(id);
        bookRepository.findByIsbn(updatedDetails.getIsbn())
                .filter(existingBook -> !existingBook.getId().equals(id))
                .ifPresent(existingBook -> {
                    throw new IllegalStateException("A book with this ISBN already exists.");
                });

        int issuedCopies = book.getTotalCopies() - book.getAvailableCopies();
        if (issuedCopies < 0) {
            throw new IllegalStateException("The book's stored copy counts are inconsistent.");
        }
        if (updatedDetails.getTotalCopies() < issuedCopies) {
            throw new IllegalArgumentException("Total copies cannot be less than the number of issued copies.");
        }

        copyBookDetails(updatedDetails, book);
        book.setTotalCopies(updatedDetails.getTotalCopies());
        book.setAvailableCopies(updatedDetails.getTotalCopies() - issuedCopies);
        return bookRepository.save(book);
    }

    @Transactional
    public void deleteBook(Long id) {
        Book book = getBookForUpdate(id);
        if (!issueRecordRepository.findByBook(book).isEmpty()
                || !reservationRepository.findByBook(book).isEmpty()) {
            throw new IllegalStateException("A book with issue or reservation history cannot be deleted.");
        }
        bookRepository.delete(book);
    }

    @Transactional(readOnly = true)
    public Book getBookById(Long id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Book not found with id " + id + "."));
    }

    @Transactional(readOnly = true)
    public Optional<Book> findBookByIsbn(String isbn) {
        return bookRepository.findByIsbn(requiredText(isbn, "ISBN", 20));
    }

    @Transactional(readOnly = true)
    public Book getBookByIsbn(String isbn) {
        String normalizedIsbn = requiredText(isbn, "ISBN", 20);
        return bookRepository.findByIsbn(normalizedIsbn)
                .orElseThrow(() -> new EntityNotFoundException("Book not found with ISBN " + normalizedIsbn + "."));
    }

    @Transactional(readOnly = true)
    public List<Book> listBooks() {
        return bookRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Book> searchByTitle(String title) {
        return bookRepository.findByTitleContainingIgnoreCase(requiredText(title, "Title search", 200));
    }

    @Transactional(readOnly = true)
    public List<Book> searchByAuthor(String author) {
        return bookRepository.findByAuthorContainingIgnoreCase(requiredText(author, "Author search", 150));
    }

    @Transactional(readOnly = true)
    public List<Book> searchByCategory(String category) {
        return bookRepository.findByCategoryIgnoreCase(requiredText(category, "Category", 100));
    }

    @Transactional(readOnly = true)
    public List<Book> listAvailableBooks() {
        return bookRepository.findByAvailableCopiesGreaterThan(0);
    }

    private Book getBookForUpdate(Long id) {
        return bookRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Book not found with id " + id + "."));
    }

    private static void validateBookDetails(Book book) {
        if (book == null) {
            throw new IllegalArgumentException("Book details are required.");
        }
        requiredText(book.getTitle(), "Title", 200);
        requiredText(book.getAuthor(), "Author", 150);
        requiredText(book.getIsbn(), "ISBN", 20);
    }

    private static void validateCopyCounts(int totalCopies, int availableCopies) {
        if (totalCopies < 0 || availableCopies < 0 || availableCopies > totalCopies) {
            throw new IllegalArgumentException("Copy counts must satisfy 0 <= availableCopies <= totalCopies.");
        }
    }

    private static void copyBookDetails(Book source, Book target) {
        target.setTitle(requiredText(source.getTitle(), "Title", 200));
        target.setAuthor(requiredText(source.getAuthor(), "Author", 150));
        target.setIsbn(requiredText(source.getIsbn(), "ISBN", 20));
        target.setPublisher(optionalText(source.getPublisher(), 150));
        target.setCategory(optionalText(source.getCategory(), 100));
        target.setEdition(optionalText(source.getEdition(), 50));
        target.setShelfLocation(optionalText(source.getShelfLocation(), 50));
    }

    private static String requiredText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }
        String normalizedValue = value.trim();
        if (normalizedValue.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters.");
        }
        return normalizedValue;
    }

    private static String optionalText(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalizedValue = value.trim();
        if (normalizedValue.length() > maxLength) {
            throw new IllegalArgumentException("Optional book details exceed the allowed length.");
        }
        return normalizedValue;
    }
}
