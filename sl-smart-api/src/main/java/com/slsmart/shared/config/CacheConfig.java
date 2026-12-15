package com.slsmart.shared.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Cache distribuído no Redis. Valores são serializados em JSON (não em serialização Java),
 * com informação de tipo restrita aos pacotes da aplicação e tipos padrão do JDK.
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig {

    @Bean
    public RedisCacheConfiguration redisCacheConfiguration(SlSmartProperties properties, ObjectMapper objectMapper) {
        BasicPolymorphicTypeValidator typeValidator = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("com.slsmart.")
                .allowIfSubType("java.util.")
                .allowIfSubType("java.time.")
                .allowIfSubType("java.math.")
                .allowIfSubType("java.lang.")
                .build();
        ObjectMapper cacheMapper = objectMapper.copy()
                .activateDefaultTyping(typeValidator, ObjectMapper.DefaultTyping.EVERYTHING);

        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(properties.cache().defaultTtl())
                .prefixCacheNameWith(properties.cache().keyPrefix())
                .disableCachingNullValues()
                .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(SerializationPair.fromSerializer(new GenericJackson2JsonRedisSerializer(cacheMapper)));
    }
}
