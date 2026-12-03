package org.example.samplemicroservice.boleto.application;

import java.util.List;
import org.example.samplemicroservice.boleto.document.CollectionSlipRenderer;
import org.example.samplemicroservice.boleto.slip.BancoDoBrasilStrategy;
import org.example.samplemicroservice.boleto.slip.BankStrategies;
import org.example.samplemicroservice.boleto.slip.BankStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the framework-free slip classes. Another bank needs only one more strategy bean. */
@Configuration(proxyBeanMethods = false)
class CollectionSlipConfiguration {
    @Bean
    BankStrategy bancoDoBrasilStrategy() {
        return new BancoDoBrasilStrategy();
    }

    @Bean
    BankStrategies bankStrategies(List<BankStrategy> strategies) {
        return new BankStrategies(strategies);
    }

    @Bean
    CollectionSlipRenderer collectionSlipRenderer() {
        return new CollectionSlipRenderer();
    }
}
