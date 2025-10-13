package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.hmdp.utils.RedisConstants.*;

@Component
public class CacheClient {

    @Resource
    private StringRedisTemplate stringRedisTemplate;


    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);

    public void set(String key, Object value, Long time, TimeUnit unit) {
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time ,unit );
    }

    public void setWithLogical(String key, Object value, Long time, TimeUnit unit ) {
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));

        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));
    }

    public <R, ID> R queryByIdWithPassThrough(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String idKey = keyPrefix + id;
        // 1.在redis里面查看是否存在
        String json = stringRedisTemplate.opsForValue().get(idKey);

        // 2.存在，返回结果
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }

        // 判断两种情况， null和“”不是null就是空字符串
        if (json != null) {
            // 返回错误信息
            return null;
        }

        // 3.不存在，则访问数据库信息，查看id是否存在
        R r = dbFallback.apply(id);

        // 4.id不存在，返回错误
        if (r == null){
            stringRedisTemplate.opsForValue().set(idKey, "", CACHE_NULL_TTL, TimeUnit.MINUTES);

            return null;
        }

        // 5.id存在，将信息保存到redis里面
        set(idKey, r, time, unit);

        return r;
    }

    public <R, ID> R queryByIdWithLogicalExpire(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit){
        String idKey = keyPrefix + id;
        // 1.在redis里面查看是否存在
        String json = stringRedisTemplate.opsForValue().get(idKey);

        // 2.redis中不存在，返回结果
        if (StrUtil.isBlank(json)) {
            return null;
        }

        // 3.命中，需要将json反序列化为对象
        RedisData bean = JSONUtil.toBean(json, RedisData.class);

        R r = JSONUtil.toBean((JSONObject) bean.getData(), type);
        LocalDateTime expireTime = bean.getExpireTime();

        // 4.查看是否过期
        if (expireTime.isAfter(LocalDateTime.now())) {
            // 4.1不过期，直接返回
            return r;
        }

        // 4.2已过期 -->> 6.缓存重建
        // 6.1获取互斥锁
        String lockKey = LOCK_SHOP_KEY + id;

        // 6.2判断锁是否获取成功
        boolean isLock = tryLock(lockKey);
        if (isLock){
            // 6.3 成功，开启独立线程，实现缓存重建
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    // 重建缓存
                    // 1.查询数据库
                    R r1 = dbFallback.apply(id);
                    // 2.写入redis
                    set(idKey, r1, time, unit);

                } catch (Exception e) {
                    throw new RuntimeException(e);
                }finally {
                    // 释放锁
                    unlock(lockKey);
                }
            });

        }
        // 6.4 失败，返回过期的商铺信息
        // 不管怎样都要返回shop信息
        return r;
    }

    private boolean tryLock(String key){
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag); // null 返回 false
    }

    private  void unlock(String key){
        stringRedisTemplate.delete(key);
    }


}
