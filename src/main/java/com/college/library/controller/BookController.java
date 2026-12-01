package com.college.library.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.college.library.controller.form.BookForm;
import com.college.library.entity.Book;
import com.college.library.service.BookService;

import jakarta.validation.Valid;

@Controller
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping("/books")
    public String listBooks(Model model) {
        model.addAttribute("books", bookService.listBooks());
        return "books/list";
    }

    @GetMapping("/books/search")
    public String searchBooks(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String isbn,
            Model model
    ) {
        List<Book> books;
        if (hasText(isbn)) {
            books = bookService.findBookByIsbn(isbn.trim()).stream().toList();
        } else if (hasText(title)) {
            books = bookService.searchByTitle(title);
        } else if (hasText(author)) {
            books = bookService.searchByAuthor(author);
        } else if (hasText(category)) {
            books = bookService.searchByCategory(category);
        } else {
            books = bookService.listBooks();
        }
        model.addAttribute("books", books);
        model.addAttribute("titleQuery", title);
        model.addAttribute("authorQuery", author);
        model.addAttribute("categoryQuery", category);
        model.addAttribute("isbnQuery", isbn);
        return "books/list";
    }

    @GetMapping("/books/{id}")
    public String bookDetails(@PathVariable Long id, Model model) {
        model.addAttribute("book", bookService.getBookById(id));
        return "books/detail";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @GetMapping("/books/new")
    public String newBookForm(Model model) {
        model.addAttribute("bookForm", new BookForm());
        model.addAttribute("formAction", "/books");
        model.addAttribute("formTitle", "Add book");
        return "books/form";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/books")
    public String addBook(
            @Valid @ModelAttribute("bookForm") BookForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            prepareBookForm(model, "/books", "Add book");
            return "books/form";
        }
        try {
            Book book = bookService.addBook(toBook(form));
            redirectAttributes.addFlashAttribute("success", "Book added.");
            return "redirect:/books/" + book.getId();
        } catch (IllegalArgumentException | IllegalStateException exception) {
            bindingResult.reject("book", exception.getMessage());
            prepareBookForm(model, "/books", "Add book");
            return "books/form";
        }
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @GetMapping("/books/{id}/edit")
    public String editBookForm(@PathVariable Long id, Model model) {
        model.addAttribute("bookForm", toForm(bookService.getBookById(id)));
        model.addAttribute("bookId", id);
        model.addAttribute("formAction", "/books/" + id + "/edit");
        model.addAttribute("formTitle", "Edit book");
        return "books/form";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/books/{id}/edit")
    public String updateBook(
            @PathVariable Long id,
            @Valid @ModelAttribute("bookForm") BookForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            prepareBookForm(model, "/books/" + id + "/edit", "Edit book");
            model.addAttribute("bookId", id);
            return "books/form";
        }
        try {
            bookService.updateBookDetails(id, toBook(form));
            redirectAttributes.addFlashAttribute("success", "Book updated.");
            return "redirect:/books/" + id;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            bindingResult.reject("book", exception.getMessage());
            prepareBookForm(model, "/books/" + id + "/edit", "Edit book");
            model.addAttribute("bookId", id);
            return "books/form";
        }
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/books/{id}/delete")
    public String deleteBook(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            bookService.deleteBook(id);
            redirectAttributes.addFlashAttribute("success", "Book deleted.");
            return "redirect:/books";
        } catch (IllegalStateException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
            return "redirect:/books/" + id;
        }
    }

    private static Book toBook(BookForm form) {
        Book book = new Book();
        book.setTitle(form.getTitle());
        book.setAuthor(form.getAuthor());
        book.setIsbn(form.getIsbn());
        book.setPublisher(form.getPublisher());
        book.setCategory(form.getCategory());
        book.setEdition(form.getEdition());
        book.setTotalCopies(form.getTotalCopies());
        book.setAvailableCopies(form.getTotalCopies());
        book.setShelfLocation(form.getShelfLocation());
        return book;
    }

    private static BookForm toForm(Book book) {
        BookForm form = new BookForm();
        form.setTitle(book.getTitle());
        form.setAuthor(book.getAuthor());
        form.setIsbn(book.getIsbn());
        form.setPublisher(book.getPublisher());
        form.setCategory(book.getCategory());
        form.setEdition(book.getEdition());
        form.setTotalCopies(book.getTotalCopies());
        form.setShelfLocation(book.getShelfLocation());
        return form;
    }

    private static void prepareBookForm(Model model, String formAction, String formTitle) {
        model.addAttribute("formAction", formAction);
        model.addAttribute("formTitle", formTitle);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
