package com.dinisjovete.restwithspringbootjava.services.upload_download;

import com.dinisjovete.restwithspringbootjava.exception.upload.FileStorageException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/*
 * ============================================================================
 * TESTE UNITÁRIO - TransactionalFileCleanup
 * ============================================================================
 *
 * O QUE ESTÁ SENDO TESTADO
 * ------------------------
 * A regra que protege o banco e o disco de ficarem em desacordo:
 *
 *   - deleteAfterCommit(arquivo): só apaga DEPOIS do commit.
 *   - replaceOnCommit(novo, anterior): commit apaga o anterior; rollback apaga o novo.
 *   - Resultado incerto (UNKNOWN): não apaga nada.
 *   - Falha ao apagar: vira log, nunca estoura para quem chamou.
 *
 * O FileStorageService é um mock. A transação é SIMULADA: ligamos a sincronização
 * do Spring à mão e, ao fim de cada teste, executamos manualmente o que o Spring
 * chamaria no commit ou no rollback.
 *
 * Padrão: ARRANGE / ACT / ASSERT (+ VERIFY). Nomes: metodo_quandoCondicao_resultado.
 * ============================================================================
 */
@ExtendWith(MockitoExtension.class)
class TransactionalFileCleanupTest {

    @Mock
    private FileStorageService fileStorageService;

    private TransactionalFileCleanup cleanup;

    /*
     * initSynchronization(): a classe registra ações para "depois do commit" e "depois
     * do rollback". Isso só funciona dentro de uma transação. Num teste unitário não há
     * transação do Spring, então ligamos a sincronização manualmente. Sem isso o
     * registro lançaria IllegalStateException.
     */
    @BeforeEach
    void setUp() {
        cleanup = new TransactionalFileCleanup(fileStorageService);
        TransactionSynchronizationManager.initSynchronization();
    }

    /*
     * Desliga a sincronização ao final de cada teste. Ela fica presa à thread; se não
     * for limpa, "vaza" para o teste seguinte. O if existe porque um teste pode já
     * ter desligado a sincronização (e clearSynchronization lança exceção se ela não
     * estiver ativa).
     */
    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    // ========================================================================
    // Auxiliares para simular o fim da transação
    // ========================================================================

    /*
     * Simula um COMMIT: chama, nesta ordem, o que o Spring chamaria nas ações
     * registradas (afterCommit e depois afterCompletion COMMITTED).
     */
    private void simulateCommit() {
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();

        synchronizations.forEach(TransactionSynchronization::afterCommit);
        synchronizations.forEach(
                s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
    }

    /*
     * Simula o fim da transação sem commit (ROLLED_BACK ou UNKNOWN): o Spring só
     * chama afterCompletion, nunca afterCommit.
     */
    private void simulateCompletion(int status) {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(status));
    }

    // ========================================================================
    // deleteAfterCommit
    // ========================================================================

    @Test
    @DisplayName("deleteAfterCommit: o arquivo só é apagado DEPOIS do commit")
    void deleteAfterCommit_whenTransactionCommits_deletesFileOnlyAfterCommit() {

        // ACT
        cleanup.deleteAfterCommit("foto.png");

        // VERIFY - antes do commit o arquivo ainda existe: se o commit falhar,
        // o banco continua apontando para ele.
        verify(fileStorageService, never()).deleteFile(any());

        simulateCommit();

        // VERIFY - depois do commit o arquivo é removido
        verify(fileStorageService).deleteFile("foto.png");
    }

    @Test
    @DisplayName("deleteAfterCommit: com rollback o arquivo é mantido")
    void deleteAfterCommit_whenTransactionRollsBack_keepsFile() {

        // ACT
        cleanup.deleteAfterCommit("foto.png");
        simulateCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        // VERIFY
        // O registro continua no banco, então o arquivo dele não pode sumir.
        verify(fileStorageService, never()).deleteFile(any());
    }

    // Um teste só para três valores: null, "" e " " (só espaços) significam "sem arquivo".
    @ParameterizedTest(name = "deleteAfterCommit: nome [{0}] -> não agenda nada")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void deleteAfterCommit_whenFileNameIsBlank_schedulesNothing(String fileName) {

        // ACT
        cleanup.deleteAfterCommit(fileName);

        // ASSERT
        // Nem chega a registrar uma ação na transação.
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());

        simulateCommit();

        // VERIFY
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("deleteAfterCommit: se apagar o arquivo falhar, o erro não é propagado")
    void deleteAfterCommit_whenDeletionFails_doesNotPropagateException() {

        // ARRANGE
        doThrow(new FileStorageException("falha ao excluir", new IOException("disco")))
                .when(fileStorageService).deleteFile("foto.png");

        // ACT
        cleanup.deleteAfterCommit("foto.png");

        // ASSERT
        // O commit já aconteceu no banco; um erro de limpeza só vira log (warn).
        assertDoesNotThrow(this::simulateCommit);
        verify(fileStorageService).deleteFile("foto.png");
    }

    @Test
    @DisplayName("deleteAfterCommit: fora de uma transação lança IllegalStateException")
    void deleteAfterCommit_whenThereIsNoTransaction_throwsIllegalStateException() {

        // ARRANGE
        // Desliga a sincronização para simular a chamada de um método sem @Transactional.
        TransactionSynchronizationManager.clearSynchronization();

        // ACT + ASSERT
        // Garante que o erro de uso aparece cedo, em vez de o arquivo nunca ser apagado.
        assertThrows(IllegalStateException.class,
                () -> cleanup.deleteAfterCommit("foto.png"));
    }

    // ========================================================================
    // replaceOnCommit
    // ========================================================================

    @Test
    @DisplayName("replaceOnCommit: no COMMIT apaga o arquivo anterior e mantém o novo")
    void replaceOnCommit_whenTransactionCommits_deletesPreviousFile() {

        // ACT
        cleanup.replaceOnCommit("novo.png", "antigo.png");

        // VERIFY - antes do commit nada foi apagado
        verify(fileStorageService, never()).deleteFile(any());

        simulateCommit();

        // VERIFY - depois do commit só o arquivo antigo é removido
        verify(fileStorageService).deleteFile("antigo.png");
        verify(fileStorageService, never()).deleteFile("novo.png");
    }

    @Test
    @DisplayName("replaceOnCommit: no ROLLBACK apaga o arquivo novo e mantém o anterior")
    void replaceOnCommit_whenTransactionRollsBack_deletesNewFileAndKeepsPrevious() {

        // ACT
        cleanup.replaceOnCommit("novo.png", "antigo.png");
        simulateCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        // VERIFY
        // O banco voltou a apontar para o antigo; o novo ficaria órfão no disco.
        verify(fileStorageService).deleteFile("novo.png");
        verify(fileStorageService, never()).deleteFile("antigo.png");
    }

    @Test
    @DisplayName("replaceOnCommit: sem arquivo anterior, o ROLLBACK ainda apaga o novo")
    void replaceOnCommit_whenThereIsNoPreviousFileAndRollsBack_deletesNewFile() {

        // ACT
        cleanup.replaceOnCommit("novo.png", null);
        simulateCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        // VERIFY
        verify(fileStorageService).deleteFile("novo.png");
    }

    @Test
    @DisplayName("replaceOnCommit: com resultado incerto (UNKNOWN) NÃO apaga nenhum arquivo")
    void replaceOnCommit_whenTransactionOutcomeIsUnknown_deletesNothing() {

        // ACT
        cleanup.replaceOnCommit("novo.png", "antigo.png");
        simulateCompletion(TransactionSynchronization.STATUS_UNKNOWN);

        // VERIFY
        // Sem saber se o commit valeu, manter os arquivos é mais seguro: um arquivo
        // órfão é menos grave que um banco apontando para um arquivo apagado.
        verify(fileStorageService, never()).deleteFile(any());
    }

    // Sem anterior (null, "" ou " "), não há nada a apagar depois do commit.
    @ParameterizedTest(name = "replaceOnCommit: anterior [{0}] -> commit não apaga nada")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void replaceOnCommit_whenPreviousFileIsBlank_deletesNothingOnCommit(String previous) {

        // ACT
        cleanup.replaceOnCommit("novo.png", previous);
        simulateCommit();

        // VERIFY
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("replaceOnCommit: anterior igual ao novo -> NÃO apaga (seria apagar o arquivo em uso)")
    void replaceOnCommit_whenPreviousEqualsNew_doesNotDelete() {

        // ACT
        cleanup.replaceOnCommit("mesmo.png", "mesmo.png");
        simulateCommit();

        // VERIFY
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("replaceOnCommit: se apagar o arquivo anterior falhar, o erro não é propagado")
    void replaceOnCommit_whenDeletingPreviousFails_doesNotPropagateException() {

        // ARRANGE
        doThrow(new FileStorageException("falha ao excluir", new IOException("disco")))
                .when(fileStorageService).deleteFile("antigo.png");

        // ACT
        cleanup.replaceOnCommit("novo.png", "antigo.png");

        // ASSERT
        // O upload já foi confirmado no banco; um erro de limpeza só vira log (warn).
        assertDoesNotThrow(this::simulateCommit);
        verify(fileStorageService).deleteFile("antigo.png");
    }
}