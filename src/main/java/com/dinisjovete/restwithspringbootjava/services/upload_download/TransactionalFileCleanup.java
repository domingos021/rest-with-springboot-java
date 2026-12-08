package com.dinisjovete.restwithspringbootjava.services.upload_download;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sincroniza a remoção de arquivos com o resultado da transação do banco.
 *
 * <p>Arquivo e banco não participam da mesma transação. Para evitar arquivos
 * órfãos ou referências quebradas, a exclusão é agendada para depois que o
 * resultado do banco for conhecido.</p>
 *
 * <p>Os métodos devem ser chamados dentro de uma transação ativa (@Transactional);
 * fora dela o Spring lança IllegalStateException ao registrar a sincronização.</p>
 */
@Component
public class TransactionalFileCleanup {

    private static final Logger logger =
            LoggerFactory.getLogger(TransactionalFileCleanup.class);

    private final FileStorageService fileStorageService;

    public TransactionalFileCleanup(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    /**
     * Agenda a exclusão de um arquivo para depois do commit da transação atual.
     *
     * <p>Se a transação sofrer rollback, o arquivo é mantido, pois o banco ainda
     * poderá referenciá-lo.</p>
     *
     * @param fileName nome do arquivo a excluir após o commit (ignorado se nulo ou vazio)
     */
    public void deleteAfterCommit(String fileName) {
        if (isBlank(fileName)) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        deleteQuietly(fileName);
                    }
                }
        );
    }

    /**
     * Agenda a limpeza ao substituir um arquivo por outro:
     * após o commit remove o anterior; em caso de rollback remove o novo.
     *
     * @param newFileName nome do novo arquivo, já armazenado
     * @param previousFileName nome do arquivo anterior, se existir
     */
    public void replaceOnCommit(String newFileName, String previousFileName) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        if (!isBlank(previousFileName)
                                && !previousFileName.equals(newFileName)) {
                            deleteQuietly(previousFileName);
                        }
                    }

                    @Override
                    public void afterCompletion(int status) {
                        // Só apaga com rollback confirmado. Em STATUS_UNKNOWN (resultado incerto
                        // do commit) o arquivo é mantido: um arquivo órfão é menos grave que
                        // uma referência quebrada no banco.
                        if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                            deleteQuietly(newFileName);
                        }
                    }
                }
        );
    }

    /**
     * Tenta excluir um arquivo sem mascarar o resultado da operação principal.
     * Uma falha aqui é apenas registrada no log.
     */
    private void deleteQuietly(String fileName) {
        try {
            fileStorageService.deleteFile(fileName);
        } catch (RuntimeException exception) {
            logger.warn(
                    "Não foi possível excluir o arquivo armazenado '{}'.",
                    fileName,
                    exception
            );
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}