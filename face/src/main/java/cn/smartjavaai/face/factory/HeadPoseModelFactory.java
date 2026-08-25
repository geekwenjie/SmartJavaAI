package cn.smartjavaai.face.factory;

import cn.smartjavaai.common.config.Config;
import cn.smartjavaai.face.config.HeadPoseConfig;
import cn.smartjavaai.face.enums.HeadPoseModelEnum;
import cn.smartjavaai.face.exception.FaceException;
import cn.smartjavaai.face.model.headpose.HeadPoseModel;
import cn.smartjavaai.face.model.headpose.Seetaface6HeadPoseModel;
import cn.smartjavaai.face.model.headpose.SixDrepNetHeadPoseModel;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 人脸姿态检测模型工厂
 * <p>
 * 支持 SeetaFace6 和 SixDRepNet 两种后端实现，通过配置切换。
 * </p>
 *
 * @author hyw
 */
@Slf4j
public class HeadPoseModelFactory {

    // 使用 volatile 和双重检查锁定来确保线程安全的单例模式
    private static volatile HeadPoseModelFactory instance;

    private static final ConcurrentHashMap<HeadPoseModelEnum, HeadPoseModel> modelMap = new ConcurrentHashMap<>();

    /**
     * 模型注册表
     */
    private static final Map<HeadPoseModelEnum, Class<? extends HeadPoseModel>> registry = new ConcurrentHashMap<>();


    public static HeadPoseModelFactory getInstance() {
        if (instance == null) {
            synchronized (HeadPoseModelFactory.class) {
                if (instance == null) {
                    instance = new HeadPoseModelFactory();
                }
            }
        }
        return instance;
    }


    /**
     * 注册模型
     * @param headPoseModelEnum 模型枚举
     * @param clazz 模型实现类
     */
    private static void registerModel(HeadPoseModelEnum headPoseModelEnum, Class<? extends HeadPoseModel> clazz) {
        registry.put(headPoseModelEnum, clazz);
    }


    /**
     * 获取模型（通过配置）
     * @param config 模型配置
     * @return 人脸姿态检测模型
     */
    public HeadPoseModel getModel(HeadPoseConfig config) {
        if (Objects.isNull(config) || Objects.isNull(config.getModelEnum())) {
            throw new FaceException("未配置人脸姿态检测模型");
        }
        return modelMap.computeIfAbsent(config.getModelEnum(), k -> {
            return createHeadPoseModel(config);
        });
    }

    /**
     * 使用 HeadPoseConfig 创建算法
     * @param config 模型配置
     * @return 人脸姿态检测模型
     */
    private HeadPoseModel createHeadPoseModel(HeadPoseConfig config) {
        Class<?> clazz = registry.get(config.getModelEnum());
        if (clazz == null) {
            throw new FaceException("Unsupported head pose model: " + config.getModelEnum());
        }
        HeadPoseModel model = null;
        try {
            model = (HeadPoseModel) clazz.newInstance();
        } catch (InstantiationException | IllegalAccessException e) {
            throw new FaceException(e);
        }
        model.loadModel(config);
        model.setFromFactory(true);
        return model;
    }


    // 初始化默认算法
    static {
        registerModel(HeadPoseModelEnum.SEETA_FACE6_MODEL, Seetaface6HeadPoseModel.class);
        registerModel(HeadPoseModelEnum.SIX_DREP_NET_MODEL, SixDrepNetHeadPoseModel.class);
        log.debug("缓存目录：{}", Config.getCachePath());
    }

    /**
     * 关闭所有已加载的模型
     */
    public void closeAll() {
        modelMap.values().forEach(model -> {
            try {
                model.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        modelMap.clear();
    }

    /**
     * 移除缓存的模型
     * @param modelEnum 模型枚举
     */
    public static void removeFromCache(HeadPoseModelEnum modelEnum) {
        modelMap.remove(modelEnum);
    }

}
