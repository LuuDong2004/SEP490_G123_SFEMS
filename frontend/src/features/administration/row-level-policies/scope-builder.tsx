import { Plus, TriangleAlert, X } from "lucide-react";
import * as React from "react";

import { Alert, AlertDescription } from "@/shared/ui/alert";
import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Input } from "@/shared/ui/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/shared/ui/select";
import { cn } from "@/shared/lib/utils";
import {
  NULLARY_OPERATORS,
  RANGE_OPERATORS,
  SET_OPERATORS,
  operatorLabel,
  type MetadataField,
  type PolicyMetadata,
  type ScopeLeaf,
  type ScopeNode,
  type ScopeValue,
} from "@/domains/row-level-policy/types";

/**
 * Bộ dựng điều kiện của chính sách. Trường, toán tử, khoá ngữ cảnh, giá trị đều chọn từ `/metadata`, không có ô gõ
 * biểu thức tự do.
 * Cây điều kiện cùng dạng với dữ liệu API lưu nên không cần chuyển đổi.
 */

type ScopeBuilderProps = {
  metadata: PolicyMetadata | undefined;
  value: ScopeNode;
  onChange: (next: ScopeNode) => void;
  /** Chính sách `write` không dùng được trường chỉ có giá trị sau khi flush. */
  action: string;
  disabled?: boolean;
};

export function ScopeBuilder({
  metadata,
  value,
  onChange,
  action,
  disabled,
}: ScopeBuilderProps) {
  if (!metadata) {
    return (
      <p className="text-muted-foreground text-sm">
        Chọn tài nguyên trước để thấy các trường dùng được.
      </p>
    );
  }

  return (
    <div className="flex flex-col gap-3">
      <NodeEditor
        metadata={metadata}
        node={value}
        onChange={onChange}
        onRemove={undefined}
        action={action}
        disabled={disabled}
        depth={0}
      />
      <p className="text-muted-foreground text-xs">
        Nhóm <span className="font-mono">all</span> để trống là khớp mọi dòng,
        tức toàn bộ dữ liệu.
      </p>
    </div>
  );
}

type NodeEditorProps = {
  metadata: PolicyMetadata;
  node: ScopeNode;
  onChange: (next: ScopeNode) => void;
  onRemove: (() => void) | undefined;
  action: string;
  disabled?: boolean;
  depth: number;
};

function NodeEditor(props: NodeEditorProps) {
  const { node } = props;

  if ("all" in node || "any" in node) {
    return <GroupEditor {...props} />;
  }
  if ("not" in node) {
    return <NotEditor {...props} />;
  }
  return <LeafEditor {...props} />;
}

function GroupEditor({
  metadata,
  node,
  onChange,
  onRemove,
  action,
  disabled,
  depth,
}: NodeEditorProps) {
  const kind = "all" in node ? "all" : "any";
  const children = ("all" in node ? node.all : (node as { any: ScopeNode[] }).any) ?? [];

  function replace(index: number, next: ScopeNode) {
    const updated = children.map((child, i) => (i === index ? next : child));
    onChange(kind === "all" ? { all: updated } : { any: updated });
  }

  function remove(index: number) {
    const updated = children.filter((_, i) => i !== index);
    onChange(kind === "all" ? { all: updated } : { any: updated });
  }

  function add(next: ScopeNode) {
    const updated = [...children, next];
    onChange(kind === "all" ? { all: updated } : { any: updated });
  }

  return (
    <div
      className={cn(
        "flex flex-col gap-3 rounded-md border p-3",
        depth > 0 && "bg-muted/30"
      )}
    >
      <div className="flex flex-wrap items-center gap-2">
        <Select
          value={kind}
          disabled={disabled}
          onValueChange={(next) =>
            onChange(next === "all" ? { all: children } : { any: children })
          }
        >
          <SelectTrigger className="w-[9.375rem]">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="all">Khớp tất cả</SelectItem>
            <SelectItem value="any">Khớp một trong</SelectItem>
          </SelectContent>
        </Select>

        <div className="flex-1" />

        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={disabled}
          onClick={() => add(newLeaf(metadata))}
        >
          <Plus className="h-3.5 w-3.5" />
          Điều kiện
        </Button>
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={disabled}
          onClick={() => add({ any: [] })}
        >
          <Plus className="h-3.5 w-3.5" />
          Nhóm
        </Button>
        {onRemove && (
          <Button
            type="button"
            variant="ghost"
            size="icon-sm"
            disabled={disabled}
            onClick={onRemove}
            aria-label="Xoá nhóm"
          >
            <X className="h-4 w-4" />
          </Button>
        )}
      </div>

      {children.length === 0 ? (
        <p className="text-muted-foreground text-sm">
          {kind === "all"
            ? "Nhóm trống, khớp mọi dòng."
            : "Nhóm trống, không khớp dòng nào."}
        </p>
      ) : (
        <div className="flex flex-col gap-2">
          {children.map((child, index) => (
            <NodeEditor
              // Dùng chỉ số làm key vì nút con không có id và không đổi thứ tự được.
              key={index}
              metadata={metadata}
              node={child}
              onChange={(next) => replace(index, next)}
              onRemove={() => remove(index)}
              action={action}
              disabled={disabled}
              depth={depth + 1}
            />
          ))}
        </div>
      )}
    </div>
  );
}

function NotEditor({
  metadata,
  node,
  onChange,
  onRemove,
  action,
  disabled,
  depth,
}: NodeEditorProps) {
  const inner = (node as { not: ScopeNode }).not;

  return (
    <div className="flex flex-col gap-2 rounded-md border border-dashed p-3">
      <div className="flex items-center gap-2">
        <Badge variant="outline">NOT</Badge>
        <div className="flex-1" />
        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={disabled}
          onClick={() => onChange(inner)}
        >
          Bỏ NOT
        </Button>
        {onRemove && (
          <Button
            type="button"
            variant="ghost"
            size="icon-sm"
            disabled={disabled}
            onClick={onRemove}
            aria-label="Xoá điều kiện"
          >
            <X className="h-4 w-4" />
          </Button>
        )}
      </div>
      <NodeEditor
        metadata={metadata}
        node={inner}
        onChange={(next) => onChange({ not: next })}
        onRemove={undefined}
        action={action}
        disabled={disabled}
        depth={depth + 1}
      />
      <NullWarning metadata={metadata} node={inner} onChange={onChange} disabled={disabled} />
    </div>
  );
}

function LeafEditor({
  metadata,
  node,
  onChange,
  onRemove,
  action,
  disabled,
}: NodeEditorProps) {
  const leaf = node as ScopeLeaf;
  const field = metadata.fields.find((candidate) => candidate.path === leaf.field);

  // Backend cũng từ chối khi lưu, báo trước ở đây.
  const notCheckSafe =
    action === "write" &&
    field !== undefined &&
    metadata.notCheckSafe.some((unsafe) => leaf.field === unsafe || leaf.field.startsWith(`${unsafe}.`));

  function update(next: Partial<ScopeLeaf>) {
    onChange({ ...leaf, ...next } as ScopeLeaf);
  }

  function changeField(path: string) {
    const target = metadata.fields.find((candidate) => candidate.path === path);
    if (!target) return;
    // Đổi trường thì đặt lại toán tử và giá trị vì chúng theo kiểu của trường cũ.
    const op = target.operators.includes(leaf.op) ? leaf.op : target.operators[0];
    onChange(defaultLeaf(target, op));
  }

  function changeOperator(op: string) {
    if (!field) return;
    onChange(defaultLeaf(field, op, leaf.value));
  }

  return (
    <div className="flex flex-col gap-2 rounded-md border p-3">
      <div className="flex flex-wrap items-center gap-2">
        <Select value={leaf.field} disabled={disabled} onValueChange={changeField}>
          <SelectTrigger className="w-[11.875rem]">
            <SelectValue placeholder="Trường" />
          </SelectTrigger>
          <SelectContent>
            {metadata.fields.map((candidate) => (
              <SelectItem key={candidate.path} value={candidate.path}>
                {candidate.path}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <Select value={leaf.op} disabled={disabled || !field} onValueChange={changeOperator}>
          <SelectTrigger className="w-[10.625rem]">
            <SelectValue placeholder="Toán tử" />
          </SelectTrigger>
          <SelectContent>
            {(field?.operators ?? []).map((op) => (
              <SelectItem key={op} value={op}>
                {operatorLabel(op)}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        {field && !NULLARY_OPERATORS.has(leaf.op) && (
          <ValueEditor
            metadata={metadata}
            field={field}
            op={leaf.op}
            value={leaf.value}
            disabled={disabled}
            onChange={(value) => update({ value })}
          />
        )}

        <div className="flex-1" />

        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={disabled}
          onClick={() => onChange({ not: leaf })}
        >
          Phủ định
        </Button>
        {onRemove && (
          <Button
            type="button"
            variant="ghost"
            size="icon-sm"
            disabled={disabled}
            onClick={onRemove}
            aria-label="Xoá điều kiện"
          >
            <X className="h-4 w-4" />
          </Button>
        )}
      </div>

      {notCheckSafe && (
        <Alert variant="destructive">
          <TriangleAlert className="h-4 w-4" />
          <AlertDescription>
            <span className="font-mono">{leaf.field}</span> chỉ có giá trị sau
            khi lưu, nên không dùng được trong chính sách ghi.
          </AlertDescription>
        </Alert>
      )}
    </div>
  );
}

/**
 * Cảnh báo khi dùng `not` trên trường có thể null.
 * Ví dụ `not(assignee.id = me)` không khớp dòng chưa có người phụ trách, vì so với null ra UNKNOWN và bị từ chối.
 * Có nút thêm nhánh `isNull`.
 */
function NullWarning({
  metadata,
  node,
  onChange,
  disabled,
}: {
  metadata: PolicyMetadata;
  node: ScopeNode;
  onChange: (next: ScopeNode) => void;
  disabled?: boolean;
}) {
  if ("all" in node || "any" in node || "not" in node) return null;

  const leaf = node as ScopeLeaf;
  const field = metadata.fields.find((candidate) => candidate.path === leaf.field);
  if (!field?.warnNotNull || NULLARY_OPERATORS.has(leaf.op)) return null;

  return (
    <Alert>
      <TriangleAlert className="h-4 w-4" />
      <AlertDescription className="flex flex-col items-start gap-2">
        <span>
          <span className="font-mono">{field.path}</span> có thể để trống. Điều
          kiện phủ định <b>không</b> khớp những dòng mà ô này trống.
        </span>
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={disabled}
          onClick={() =>
            onChange({
              any: [{ not: leaf }, { field: field.path, op: "isNull" }],
            })
          }
        >
          Khớp cả các dòng mà nó trống
        </Button>
      </AlertDescription>
    </Alert>
  );
}

function ValueEditor({
  metadata,
  field,
  op,
  value,
  onChange,
  disabled,
}: {
  metadata: PolicyMetadata;
  field: MetadataField;
  op: string;
  value: ScopeValue | undefined;
  onChange: (next: ScopeValue) => void;
  disabled?: boolean;
}) {
  const isContext = value !== undefined && "ctx" in value;

  // Chỉ đưa ra khoá ngữ cảnh cùng kiểu với trường và hợp với toán tử.
  const usableKeys = metadata.context.filter(
    (candidate) =>
      candidate.collection === SET_OPERATORS.has(op) &&
      compatible(candidate.type, field.type)
  );

  const literal = value !== undefined && "lit" in value ? value.lit : undefined;

  return (
    <div className="flex flex-wrap items-center gap-2">
      <Select
        value={isContext ? "ctx" : "lit"}
        disabled={disabled}
        onValueChange={(next) =>
          onChange(
            next === "ctx"
              ? { ctx: usableKeys[0]?.key ?? "" }
              : { lit: emptyLiteral(op) }
          )
        }
      >
        <SelectTrigger className="w-[8.125rem]">
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value="lit">một giá trị</SelectItem>
          <SelectItem value="ctx" disabled={usableKeys.length === 0}>
            của người gọi
          </SelectItem>
        </SelectContent>
      </Select>

      {isContext ? (
        <Select
          value={(value as { ctx: string }).ctx}
          disabled={disabled}
          onValueChange={(next) => onChange({ ctx: next })}
        >
          <SelectTrigger className="w-[13.125rem]">
            <SelectValue placeholder="Khoá ngữ cảnh" />
          </SelectTrigger>
          <SelectContent>
            {usableKeys.map((candidate) => (
              <SelectItem key={candidate.key} value={candidate.key}>
                {candidate.key}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      ) : (
        <LiteralEditor
          field={field}
          op={op}
          value={literal}
          disabled={disabled}
          onChange={(next) => onChange({ lit: next })}
        />
      )}
    </div>
  );
}

function LiteralEditor({
  field,
  op,
  value,
  onChange,
  disabled,
}: {
  field: MetadataField;
  op: string;
  value: unknown;
  onChange: (next: unknown) => void;
  disabled?: boolean;
}) {
  if (RANGE_OPERATORS.has(op)) {
    const bounds = Array.isArray(value) ? value : ["", ""];
    return (
      <div className="flex items-center gap-1">
        <Input
          className="w-[9.375rem]"
          type={inputType(field.type)}
          disabled={disabled}
          value={String(bounds[0] ?? "")}
          onChange={(e) => onChange([e.target.value, bounds[1] ?? ""])}
        />
        <span className="text-muted-foreground text-xs">và</span>
        <Input
          className="w-[9.375rem]"
          type={inputType(field.type)}
          disabled={disabled}
          value={String(bounds[1] ?? "")}
          onChange={(e) => onChange([bounds[0] ?? "", e.target.value])}
        />
      </div>
    );
  }

  if (SET_OPERATORS.has(op)) {
    const values = Array.isArray(value) ? value : [];

    if (field.type === "enum") {
      return (
        <div className="flex flex-wrap items-center gap-1">
          {field.values.map((option) => {
            const selected = values.includes(option);
            return (
              <Button
                key={option}
                type="button"
                size="sm"
                variant={selected ? "default" : "outline"}
                disabled={disabled}
                onClick={() =>
                  onChange(
                    selected
                      ? values.filter((candidate) => candidate !== option)
                      : [...values, option]
                  )
                }
              >
                {option}
              </Button>
            );
          })}
        </div>
      );
    }

    return (
      <Input
        className="w-[15rem]"
        placeholder="Phân cách bằng dấu phẩy"
        disabled={disabled}
        value={values.join(", ")}
        onChange={(e) =>
          onChange(
            e.target.value
              .split(",")
              .map((part) => part.trim())
              .filter((part) => part.length > 0)
          )
        }
      />
    );
  }

  if (field.type === "enum") {
    return (
      <Select
        value={typeof value === "string" ? value : ""}
        disabled={disabled}
        onValueChange={onChange}
      >
        <SelectTrigger className="w-[11.875rem]">
          <SelectValue placeholder="Giá trị" />
        </SelectTrigger>
        <SelectContent>
          {field.values.map((option) => (
            <SelectItem key={option} value={option}>
              {option}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
    );
  }

  if (field.type === "boolean") {
    return (
      <Select
        value={value === true ? "true" : "false"}
        disabled={disabled}
        onValueChange={(next) => onChange(next === "true")}
      >
        <SelectTrigger className="w-[8.125rem]">
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value="true">đúng</SelectItem>
          <SelectItem value="false">sai</SelectItem>
        </SelectContent>
      </Select>
    );
  }

  return (
    <Input
      className="w-[11.875rem]"
      type={inputType(field.type)}
      disabled={disabled}
      value={value === undefined || value === null ? "" : String(value)}
      onChange={(e) =>
        onChange(
          field.type === "long" || field.type === "number"
            ? e.target.value === ""
              ? ""
              : Number(e.target.value)
            : e.target.value
        )
      }
    />
  );
}

function newLeaf(metadata: PolicyMetadata): ScopeNode {
  const field = metadata.fields[0];
  if (!field) return { all: [] };
  return defaultLeaf(field, field.operators[0]);
}

/** Điều kiện mặc định có giá trị đúng dạng theo toán tử. */
function defaultLeaf(
  field: MetadataField,
  op: string,
  previous?: ScopeValue
): ScopeLeaf {
  if (NULLARY_OPERATORS.has(op)) {
    // Hai toán tử này không có giá trị đi kèm, gửi kèm thì API từ chối.
    return { field: field.path, op };
  }
  if (previous && "ctx" in previous) {
    return { field: field.path, op, value: previous };
  }
  return { field: field.path, op, value: { lit: emptyLiteral(op) } };
}

function emptyLiteral(op: string): unknown {
  if (SET_OPERATORS.has(op)) return [];
  if (RANGE_OPERATORS.has(op)) return ["", ""];
  return "";
}

function inputType(type: string): string {
  if (type === "date") return "date";
  if (type === "datetime") return "datetime-local";
  if (type === "long" || type === "number") return "number";
  return "text";
}

/** Các kiểu số dùng lẫn được, kiểu khác phải trùng, giống backend. */
function compatible(contextType: string, fieldType: string): boolean {
  if (contextType === fieldType) return true;
  const numeric = new Set(["long", "number"]);
  return numeric.has(contextType) && numeric.has(fieldType);
}
