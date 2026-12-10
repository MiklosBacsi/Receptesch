import { describe, expect, it } from 'vitest';
import {
  getStepCookStatus,
  stepsToMermaid,
  wouldCreateCycle,
  type DagStepLike,
} from './mermaidGraph';

describe('mermaidGraph', () => {
  const sample: DagStepLike[] = [
    { stepNumber: 1, title: 'Víz forralása', description: '', durationMin: 8, dependsOn: [] },
    { stepNumber: 2, title: 'Szalonna pirítása', description: '', durationMin: 6, dependsOn: [] },
    { stepNumber: 3, title: 'Tészta főzése', description: '', durationMin: 10, dependsOn: [1] },
    { stepNumber: 4, title: 'Összeforgatás', description: '', durationMin: 2, dependsOn: [2, 3] },
  ];

  it('detects direct, self, and transitive cycles accurately', () => {
    expect(wouldCreateCycle(sample, 1, 1)).toBe(true);
    expect(wouldCreateCycle(sample, 4, 1)).toBe(true); // 1 -> 3 -> 4 -> 1
    expect(wouldCreateCycle(sample, 3, 1)).toBe(true); // 1 -> 3 -> 1
    expect(wouldCreateCycle(sample, 2, 3)).toBe(false); // valid parallel link
  });

  it('computes cook mode status transitions (ready / locked / done)', () => {
    const valid = new Set(sample.map((s) => s.stepNumber));
    const done = new Set<number>();

    expect(getStepCookStatus(sample[0], done, valid)).toBe('ready');
    expect(getStepCookStatus(sample[1], done, valid)).toBe('ready');
    expect(getStepCookStatus(sample[2], done, valid)).toBe('locked');
    expect(getStepCookStatus(sample[3], done, valid)).toBe('locked');

    done.add(1);
    expect(getStepCookStatus(sample[0], done, valid)).toBe('done');
    expect(getStepCookStatus(sample[2], done, valid)).toBe('ready');
    expect(getStepCookStatus(sample[3], done, valid)).toBe('locked');

    done.add(2);
    done.add(3);
    expect(getStepCookStatus(sample[3], done, valid)).toBe('ready');
  });

  it('generates Mermaid code with Hungarian durations and cook status classes', () => {
    expect(stepsToMermaid([])).toBe('');

    const code = stepsToMermaid(sample, {
      direction: 'LR',
      completedSteps: new Set([1]),
    });

    expect(code).toContain('flowchart LR');
    expect(code).toContain('S1("✓ 1. Víz forralása · 8 perc")');
    expect(code).toContain('S1 --> S3');
    expect(code).toContain('S2 --> S4');
    expect(code).toContain('class S1 done');
    expect(code).toContain('class S2 ready');
    expect(code).toContain('class S3 ready');
    expect(code).toContain('class S4 locked');
  });
});
