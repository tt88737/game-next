import type { LotteryGameKind } from '@/api/types';

export interface RoomOption {
  roomCode: string;
  label: string;
  cycleSeconds: number;
}

export interface GameKindMeta {
  gameKind: LotteryGameKind;
  label: string;
  subtitle: string;
  rooms: RoomOption[];
}

export interface BetSelection {
  playCode: string;
  betContent: string;
  displayLabel: string;
  odds: string;
  minBet?: string;
  maxBet?: string;
  periodMaxBet?: string;
  enabled?: boolean;
}

export const LOTTERY_GAMES: GameKindMeta[] = [
  {
    gameKind: 'WINGO',
    label: 'WinGo',
    subtitle: '红绿紫猜色 · 大小 · 0~9 猜号',
    rooms: [
      { roomCode: '100', label: '30s', cycleSeconds: 30 },
      { roomCode: '101', label: '1Min', cycleSeconds: 60 },
      { roomCode: '102', label: '3Min', cycleSeconds: 180 },
      { roomCode: '103', label: '5Min', cycleSeconds: 300 },
      { roomCode: '104', label: '10Min', cycleSeconds: 600 },
    ],
  },
  {
    gameKind: 'TRX_WINGO',
    label: 'TrxWinGo',
    subtitle: '链上区块哈希末位开奖',
    rooms: [
      { roomCode: '401', label: '1Min', cycleSeconds: 60 },
      { roomCode: '402', label: '3Min', cycleSeconds: 180 },
      { roomCode: '403', label: '5Min', cycleSeconds: 300 },
      { roomCode: '404', label: '10Min', cycleSeconds: 600 },
    ],
  },
  {
    gameKind: 'FIVE_D',
    label: '5D',
    subtitle: '五位定位胆 · 大小单双',
    rooms: [
      { roomCode: '301', label: '1Min', cycleSeconds: 60 },
      { roomCode: '302', label: '3Min', cycleSeconds: 180 },
      { roomCode: '303', label: '5Min', cycleSeconds: 300 },
      { roomCode: '304', label: '10Min', cycleSeconds: 600 },
    ],
  },
  {
    gameKind: 'K3',
    label: 'K3',
    subtitle: '三骰和值 · 大小单双 · 形态',
    rooms: [
      { roomCode: '201', label: '1Min', cycleSeconds: 60 },
      { roomCode: '202', label: '3Min', cycleSeconds: 180 },
      { roomCode: '203', label: '5Min', cycleSeconds: 300 },
      { roomCode: '204', label: '10Min', cycleSeconds: 600 },
    ],
  },
  {
    gameKind: 'DRAGON_TIGER',
    label: '龙虎斗',
    subtitle: '龙虎和极速对决 · 高赔率猜胜负',
    rooms: [
      { roomCode: '501', label: '1Min', cycleSeconds: 60 },
      { roomCode: '502', label: '3Min', cycleSeconds: 180 },
      { roomCode: '503', label: '5Min', cycleSeconds: 300 },
      { roomCode: '504', label: '10Min', cycleSeconds: 600 },
    ],
  },
];

export const DRAGON_TIGER_OPTIONS: BetSelection[] = [
  { playCode: 'DRAGON_TIGER', betContent: 'DRAGON', displayLabel: '龙 (Dragon)', odds: '2.00' },
  { playCode: 'DRAGON_TIGER', betContent: 'TIGER', displayLabel: '虎 (Tiger)', odds: '2.00' },
  { playCode: 'DRAGON_TIGER', betContent: 'TIE', displayLabel: '和 (Tie)', odds: '9.00' },
];

export const WINGO_COLOR_OPTIONS: BetSelection[] = [
  { playCode: 'COLOR', betContent: 'GREEN', displayLabel: '绿', odds: '2.00' },
  { playCode: 'COLOR', betContent: 'VIOLET', displayLabel: '紫', odds: '4.50' },
  { playCode: 'COLOR', betContent: 'RED', displayLabel: '红', odds: '2.00' },
];

export const WINGO_BIG_SMALL_OPTIONS: BetSelection[] = [
  { playCode: 'BIG_SMALL', betContent: 'BIG', displayLabel: '大 (5-9)', odds: '2.00' },
  { playCode: 'BIG_SMALL', betContent: 'SMALL', displayLabel: '小 (0-4)', odds: '2.00' },
];

export const WINGO_NUMBERS: number[] = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9];

export const FIVE_D_POSITIONS = [
  { key: 'A', label: 'A 位' },
  { key: 'B', label: 'B 位' },
  { key: 'C', label: 'C 位' },
  { key: 'D', label: 'D 位' },
  { key: 'E', label: 'E 位' },
  { key: 'SUM', label: '总和' },
] as const;

export const FIVE_D_PROP_OPTIONS = [
  { code: 'BIG', label: '大', odds: '2.00' },
  { code: 'SMALL', label: '小', odds: '2.00' },
  { code: 'ODD', label: '单', odds: '2.00' },
  { code: 'EVEN', label: '双', odds: '2.00' },
] as const;

export const K3_SUM_OPTIONS: Array<{ value: string; odds: string }> = [
  { value: '3', odds: '207.36' },
  { value: '4', odds: '69.12' },
  { value: '5', odds: '34.56' },
  { value: '6', odds: '20.74' },
  { value: '7', odds: '13.83' },
  { value: '8', odds: '9.88' },
  { value: '9', odds: '8.30' },
  { value: '10', odds: '7.68' },
  { value: '11', odds: '7.68' },
  { value: '12', odds: '8.30' },
  { value: '13', odds: '9.88' },
  { value: '14', odds: '13.83' },
  { value: '15', odds: '20.74' },
  { value: '16', odds: '34.56' },
  { value: '17', odds: '69.12' },
  { value: '18', odds: '207.36' },
];

export const K3_PROP_OPTIONS: BetSelection[] = [
  { playCode: 'SUM', betContent: 'BIG', displayLabel: '大 (11-18)', odds: '2.00' },
  { playCode: 'SUM', betContent: 'SMALL', displayLabel: '小 (3-10)', odds: '2.00' },
  { playCode: 'SUM', betContent: 'ODD', displayLabel: '单', odds: '2.00' },
  { playCode: 'SUM', betContent: 'EVEN', displayLabel: '双', odds: '2.00' },
];

export const K3_PATTERN_OPTIONS: BetSelection[] = [
  { playCode: 'THREE_SAME', betContent: 'ANY', displayLabel: '三同号通选', odds: '34.56' },
  { playCode: 'THREE_CONSEC', betContent: 'ANY', displayLabel: '三连号通选', odds: '8.64' },
  { playCode: 'THREE_DIFF', betContent: '1,2,3', displayLabel: '三不同号(1,2,3)', odds: '34.56' },
];

export function getWingoBallColorClass(num: number): string {
  if (num === 0) return 'ball-red-violet';
  if (num === 5) return 'ball-green-violet';
  return num % 2 === 1 ? 'ball-green' : 'ball-red';
}

export function formatCountdown(totalSeconds: number): string {
  const safe = Math.max(0, Math.floor(totalSeconds));
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

export function formatBetStatus(status: number): { text: string; type: 'warning' | 'success' | 'default' } {
  if (status === 1) return { text: '已中奖', type: 'success' };
  if (status === 2) return { text: '未中奖', type: 'default' };
  return { text: '待开奖', type: 'warning' };
}
