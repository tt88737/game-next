import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.gamenext.h5',
  appName: 'Game Next',
  webDir: 'dist',
  server: {
    androidScheme: 'https',
    // 真机局域网开发调试 HTTP 接口时，可取消下方注释以允许明文流量：
    // cleartext: true,
  },
};

export default config;
