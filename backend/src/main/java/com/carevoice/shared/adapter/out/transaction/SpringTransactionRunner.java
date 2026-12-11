package com.carevoice.shared.adapter.out.transaction;

import com.carevoice.shared.application.port.TransactionRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

/**
 * Runs a use case in a local transaction.
 * <p>
 * Propagation is REQUIRED (the reference draft used REQUIRES_NEW). A call from a web request starts
 * a new transaction. A call from an {@code @ApplicationModuleListener}, which already runs in its
 * own new transaction after the publisher committed, joins that transaction, so the handler's work
 * and its events commit together.
 */
@Component
class SpringTransactionRunner implements TransactionRunner {

    private final TransactionTemplate template;

    SpringTransactionRunner(PlatformTransactionManager transactionManager) {
        this.template = new TransactionTemplate(transactionManager);
        this.template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return template.execute(status -> work.get());
    }
}
