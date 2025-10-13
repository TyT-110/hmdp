package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.utils.CacheClient;
import com.hmdp.utils.RedisConstants;
import com.hmdp.utils.RedisData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.*;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    CacheClient cacheClient;

    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);
    @Override
    public Result queryById(Long id) {
        // 缓存穿透
//        Shop shop = queryByIdWithPassThrough(id);
//        Shop shop = cacheClient.queryByIdWithPassThrough(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        // 互斥锁解决缓存穿透
//        Shop shop = queryByIdWithMutex(id);
        // 逻辑过期解决缓存穿透
//        Shop shop = queryByIdWithLogicalExpire(id);
        Shop shop = cacheClient.queryByIdWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        if (shop == null) {
            return Result.fail("店铺信息不存在！");
        }
        return Result.ok(shop);
    }

    /*public Shop queryByIdWithLogicalExpire(Long id){
        String idKey = CACHE_SHOP_KEY + id;
        // 1.在redis里面查看是否存在
        String shopJson = stringRedisTemplate.opsForValue().get(idKey);

        // 2.redis中不存在，返回结果
        if (StrUtil.isBlank(shopJson)) {
            return null;
        }

        // 3.命中，需要将json反序列化为对象
        RedisData bean = JSONUtil.toBean(shopJson, RedisData.class);
        Shop shop = JSONUtil.toBean((JSONObject) bean.getData(), Shop.class);
        LocalDateTime expireTime = bean.getExpireTime();

        // 4.查看是否过期
        if (expireTime.isAfter(LocalDateTime.now())) {
            // 4.1不过期，直接返回
            return shop;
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
                    this.saveShop2Redis(id, 30L);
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
        return shop;
    }*/

    /*public Shop queryByIdWithMutex(Long id){
        String idKey = CACHE_SHOP_KEY + id;
        // 1.在redis里面查看是否存在
        String shopJson = stringRedisTemplate.opsForValue().get(idKey);

        // 2.存在，返回结果
        if (StrUtil.isNotBlank(shopJson)) {
            return JSONUtil.toBean(shopJson, Shop.class);
        }

        // 判断两种情况， null和“”不是null就是空字符串
        if (shopJson != null) {
            // 返回错误信息
            return null;
        }

        // 3.不存在,缓存重建
        // 3.1 获取互斥锁
        String lockKey = LOCK_SHOP_KEY + id;
        Shop shop = null;
        try {
            boolean isLock = tryLock(lockKey);
            // 3.2 判断是否获取成功
            if (!isLock) {
                // 3.3 失败，进行休眠,并且重试
                Thread.sleep(50);
                return queryByIdWithMutex(id);
            }
            // 3.4 获取成功，则访问数据库信息，查看id是否存在
            shop = getById(id);

            // 4.id不存在，返回错误
            if (shop == null){
                stringRedisTemplate.opsForValue().set(idKey, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            // 5.id存在，将信息保存到redis里面
            stringRedisTemplate.opsForValue().set(idKey, JSONUtil.toJsonStr(shop), CACHE_SHOP_TTL, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
                throw new RuntimeException(e);

        }finally {
            // 6.释放锁
            unlock(lockKey);
        }

        return shop;
    }*/

    /*
    public Shop queryByIdWithPassThrough(Long id){
        String idKey = CACHE_SHOP_KEY + id;
        // 1.在redis里面查看是否存在
        String shopJson = stringRedisTemplate.opsForValue().get(idKey);

        // 2.存在，返回结果
        if (StrUtil.isNotBlank(shopJson)) {
            return JSONUtil.toBean(shopJson, Shop.class);
        }

        // 判断两种情况， null和“”不是null就是空字符串
        if (shopJson != null) {
            // 返回错误信息
            return null;
        }

        // 3.不存在，则访问数据库信息，查看id是否存在
        Shop shop = getById(id);

        // 4.id不存在，返回错误
        if (shop == null){
            stringRedisTemplate.opsForValue().set(idKey, "", CACHE_NULL_TTL, TimeUnit.MINUTES);

            return null;
        }

        // 5.id存在，将信息保存到redis里面
        stringRedisTemplate.opsForValue().set(idKey, JSONUtil.toJsonStr(shop), CACHE_SHOP_TTL, TimeUnit.MINUTES);

        return shop;
    }
    */


   /* private boolean tryLock(String key){
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag); // null 返回 false
    }

    private  void unlock(String key){
        stringRedisTemplate.delete(key);
    }*/


/*
    public void saveShop2Redis(Long id, Long expireSeconds){
        // 查询店铺信息id
        Shop shop = getById(id);

        // 设置逻辑过期时间
        RedisData redisData = new RedisData();
        redisData.setData(shop);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(expireSeconds));

        // 存储到redis当中
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
    }
*/

    @Override
    @Transactional
    public Result updateShop(Shop shop) {
        Long id = shop.getId();
        if(id == null) {
            return  Result.fail("店铺id不能为空！");
        }
        // 1. 更新数据库
        updateById(shop);

        // 2. 删除缓存
        stringRedisTemplate.delete(CACHE_SHOP_KEY + id);
        return Result.ok();
    }
}
