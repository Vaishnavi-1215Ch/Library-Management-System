package com.college.library.controller;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.college.library.config.PasswordEncoderConfig;
import com.college.library.config.SecurityConfiguration;
import com.college.library.entity.Book;
import com.college.library.repository.UserRepository;
import com.college.library.service.BookService;

@WebMvcTest(BookController.class)
@Import({SecurityConfiguration.class, PasswordEncoderConfig.class, WebModelAdvice.class, PageExceptionHandler.class})
class BookControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void memberCanBrowseBooks() throws Exception {
        when(bookService.listBooks()).thenReturn(List.of());

        mockMvc.perform(get("/books").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(view().name("books/list"));

        verify(bookService).listBooks();
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberCannotOpenStaffBookForm() throws Exception {
        mockMvc.perform(get("/books/new"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookService);
    }

    @Test
    void csrfIsRequiredForBookChanges() throws Exception {
        mockMvc.perform(post("/books")
                        .with(user("librarian@example.com").roles("LIBRARIAN"))
                        .param("title", "Example")
                        .param("author", "Author")
                        .param("isbn", "123")
                        .param("totalCopies", "1"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookService);
    }

    @Test
    void librarianCanOpenBookForm() throws Exception {
        mockMvc.perform(get("/books/new").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("books/form"));
    }

    @Test
    void csrfProtectedWritePassesTheSecurityFilterForStaff() throws Exception {
        Book createdBook = new Book();
        createdBook.setId(5L);
        when(bookService.addBook(any(Book.class))).thenReturn(createdBook);

        mockMvc.perform(post("/books")
                        .with(user("librarian@example.com").roles("LIBRARIAN"))
                        .with(csrf())
                        .param("title", "Example")
                        .param("author", "Author")
                        .param("isbn", "123")
                        .param("totalCopies", "1"))
                .andExpect(status().is3xxRedirection());

        verify(bookService).addBook(any(Book.class));
    }

    @Test
    void adminCanAddBookWithCsrfProtection() throws Exception {
        Book createdBook = new Book();
        createdBook.setId(6L);
        when(bookService.addBook(any(Book.class))).thenReturn(createdBook);

        mockMvc.perform(post("/books")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("title", "Example")
                        .param("author", "Author")
                        .param("isbn", "123")
                        .param("totalCopies", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/books/6"));

        verify(bookService).addBook(any(Book.class));
    }

    @Test
    void publicSearchByIsbnRendersMatchingBook() throws Exception {
        Book book = new Book();
        book.setId(9L);
        book.setTitle("Searchable book");
        book.setAuthor("Author");
        book.setIsbn("123");
        when(bookService.findBookByIsbn("123")).thenReturn(Optional.of(book));

        mockMvc.perform(get("/books/search").param("isbn", "123"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("Searchable book")));

        verify(bookService).findBookByIsbn("123");
    }

    @Test
    void publicCatalogueSupportsTitleAuthorAndCategorySearch() throws Exception {
        when(bookService.searchByTitle("History")).thenReturn(List.of());
        when(bookService.searchByAuthor("A. Reader")).thenReturn(List.of());
        when(bookService.searchByCategory("Science")).thenReturn(List.of());

        mockMvc.perform(get("/books/search").param("title", "History"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/books/search").param("author", "A. Reader"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/books/search").param("category", "Science"))
                .andExpect(status().isOk());

        verify(bookService).searchByTitle("History");
        verify(bookService).searchByAuthor("A. Reader");
        verify(bookService).searchByCategory("Science");
    }

    @Test
    void publicBookDetailsRenderFromTheService() throws Exception {
        Book book = new Book();
        book.setId(9L);
        book.setTitle("Book details title");
        book.setAuthor("Author");
        book.setIsbn("123");
        book.setTotalCopies(1);
        book.setAvailableCopies(1);
        when(bookService.getBookById(9L)).thenReturn(book);

        mockMvc.perform(get("/books/9"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("Book details title")));
    }
}
