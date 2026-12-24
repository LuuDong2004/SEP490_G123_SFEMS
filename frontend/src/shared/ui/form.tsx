import * as React from "react";
import * as LabelPrimitive from "@radix-ui/react-label";
import { Slot } from "@radix-ui/react-slot";
import {
  Controller,
  FormProvider,
  useFormContext,
  useFormState,
  type ControllerProps,
  type FieldPath,
  type FieldValues,
} from "react-hook-form";

import { cn } from "@/shared/lib/utils";
import { Label } from "@/shared/ui/label";

const Form = FormProvider;

type FormFieldContextValue<
  TFieldValues extends FieldValues = FieldValues,
  TName extends FieldPath<TFieldValues> = FieldPath<TFieldValues>
> = {
  name: TName;
  /** Ô có luật `required`, nhãn tự gắn dấu *. */
  required?: boolean;
};

/**
 * Các ô chỉ bắt buộc khi trình phiếu (lưu nháp vẫn để trống được), do trang lập phiếu khai.
 * Tên khớp đúng hoặc là tiền tố (`room` khớp ô `room.id`).
 */
const RequiredFieldsContext = React.createContext<ReadonlySet<string>>(new Set());

function RequiredFieldsProvider({ names, children }: { names: ReadonlySet<string>; children: React.ReactNode }) {
  // Trang lập phiếu tạo lại tập này ở mỗi lần vẽ, nên chỉ đổi khi nội dung đổi để các nhãn không vẽ lại theo từng
  // phím gõ.
  const key = [...names].sort((a, b) => a.localeCompare(b, "vi")).join("|");
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const value = React.useMemo(() => names, [key]);
  return <RequiredFieldsContext.Provider value={value}>{children}</RequiredFieldsContext.Provider>;
}

/** `rules.required` có thể là chuỗi, `true` hoặc `{ value, message }`. */
function rulesRequire(rules: unknown): boolean {
  const required = (rules as { required?: unknown } | undefined)?.required;
  if (required && typeof required === "object" && "value" in required) {
    return !!(required as { value: unknown }).value;
  }
  return !!required;
}

const FormFieldContext = React.createContext<FormFieldContextValue>(
  {} as FormFieldContextValue
);

type Validator = (value: unknown, values: unknown) => unknown;

/** Ô trống theo nghĩa `required` của react-hook-form. */
const isEmptyValue = (v: unknown) => v == null || v === "" || (Array.isArray(v) && v.length === 0);

function requiredMessage(required: unknown): string {
  if (typeof required === "string") return required;
  if (required && typeof required === "object" && "message" in required) {
    return String((required as { message?: unknown }).message ?? "");
  }
  return "";
}

/**
 * Đọc luật `required` và `validate` theo lần vẽ mới nhất. react-hook-form chỉ đăng ký `rules` của Controller
 * một lần, nên ô bắt buộc theo điều kiện sẽ giữ mãi luật cũ. Hai luật này đi qua một hàm `validate` cố định
 * đọc luật hiện tại từ ref, các luật khác giữ nguyên.
 */
function useLiveRules(rules: ControllerProps["rules"]) {
  const latest = React.useRef(rules);
  latest.current = rules;
  // Giữ nguyên suốt đời ô vì react-hook-form chỉ đăng ký một lần.
  const [stable] = React.useState(() => {
    const run = (value: unknown, values: unknown): unknown => {
      const r = latest.current as { required?: unknown; validate?: Validator | Record<string, Validator> } | undefined;
      if (rulesRequire(r) && isEmptyValue(value)) return requiredMessage(r?.required) || false;
      const v = r?.validate;
      if (!v) return true;
      const fns = typeof v === "function" ? [v] : Object.values(v);
      for (let i = 0; i < fns.length; i++) {
        const res = fns[i](value, values);
        if (res instanceof Promise) {
          // Có luật bất đồng bộ thì chạy tiếp phần còn lại theo thứ tự.
          return (async () => {
            const first = await res;
            if (first !== true && first !== undefined) return first;
            for (const fn of fns.slice(i + 1)) {
              const next = await fn(value, values);
              if (next !== true && next !== undefined) return next;
            }
            return true;
          })();
        }
        if (res !== true && res !== undefined) return res;
      }
      return true;
    };
    const rest: Record<string, unknown> = { ...(rules ?? {}) };
    delete rest.required;
    delete rest.validate;
    return { ...rest, validate: run } as ControllerProps["rules"];
  });
  return stable;
}

const FormField = <
  TFieldValues extends FieldValues = FieldValues,
  TName extends FieldPath<TFieldValues> = FieldPath<TFieldValues>
>({
  ...props
}: ControllerProps<TFieldValues, TName>) => {
  const rules = useLiveRules(props.rules as ControllerProps["rules"]);
  return (
    <FormFieldContext.Provider value={{ name: props.name, required: rulesRequire(props.rules) }}>
      <Controller {...props} rules={rules as ControllerProps<TFieldValues, TName>["rules"]} />
    </FormFieldContext.Provider>
  );
};

const useFormField = () => {
  const fieldContext = React.useContext(FormFieldContext);
  const itemContext = React.useContext(FormItemContext);
  const { getFieldState } = useFormContext();
  const formState = useFormState({ name: fieldContext.name });
  const fieldState = getFieldState(fieldContext.name, formState);

  if (!fieldContext) {
    throw new Error("useFormField should be used within <FormField>");
  }

  const { id, typing } = itemContext;

  return {
    id,
    name: fieldContext.name,
    formItemId: `${id}-form-item`,
    formDescriptionId: `${id}-form-item-description`,
    formMessageId: `${id}-form-item-message`,
    ...fieldState,
    // Đang gõ thì chưa báo lỗi, rời ô mới báo.
    error: typing ? undefined : fieldState.error,
  };
};

type FormItemContextValue = {
  id: string;
  /** Đang gõ trong ô này, từ lần gõ đầu tới khi rời ô. */
  typing?: boolean;
};

const FormItemContext = React.createContext<FormItemContextValue>(
  {} as FormItemContextValue
);

/**
 * Một ô của form. Lỗi chỉ hiện khi con trỏ rời ô, không hiện lúc đang gõ. Tính từ lần gõ đầu chứ không từ lúc focus,
 * vì lưu hỏng thì form đưa con trỏ tới ô sai và lỗi phải hiện ngay ở đó.
 */
function FormItem({ className, onInput, onBlur, ...props }: React.ComponentProps<"div">) {
  const id = React.useId();
  const [typing, setTyping] = React.useState(false);

  return (
    <FormItemContext.Provider value={{ id, typing }}>
      <div
        data-slot="form-item"
        className={cn("grid gap-2", className)}
        onInput={(e) => {
          if (!typing) setTyping(true);
          onInput?.(e);
        }}
        onBlur={(e) => {
          if (typing && !e.currentTarget.contains(e.relatedTarget as Node | null)) setTyping(false);
          onBlur?.(e);
        }}
        {...props}
      />
    </FormItemContext.Provider>
  );
}

/**
 * Nhãn ô, tự thêm dấu * khi ô có luật `required` hoặc nằm trong danh sách bắt buộc khi trình
 * (`RequiredFieldsProvider`). Truyền `required` khi luật nằm ngoài ô, ví dụ kiểm bằng `validate`.
 */
function FormLabel({
  className,
  required,
  children,
  ...props
}: React.ComponentProps<typeof LabelPrimitive.Root> & { required?: boolean }) {
  const { error, formItemId } = useFormField();
  const field = React.useContext(FormFieldContext);
  const submitRequired = React.useContext(RequiredFieldsContext);
  const name = String(field.name ?? "");
  const marked =
    required ??
    (!!field.required ||
      [...submitRequired].some((n) => name === n || name.startsWith(`${n}.`)));

  return (
    <Label
      data-slot="form-label"
      data-error={!!error}
      className={cn("data-[error=true]:text-destructive", className)}
      htmlFor={formItemId}
      {...props}
    >
      {children}
      {marked ? <span className="text-destructive" aria-hidden> *</span> : null}
    </Label>
  );
}

function FormControl({ ...props }: React.ComponentProps<typeof Slot>) {
  const { error, formItemId, formDescriptionId, formMessageId } =
    useFormField();

  return (
    <Slot
      data-slot="form-control"
      id={formItemId}
      aria-describedby={
        !error
          ? `${formDescriptionId}`
          : `${formDescriptionId} ${formMessageId}`
      }
      aria-invalid={!!error}
      {...props}
    />
  );
}

function FormDescription({ className, ...props }: React.ComponentProps<"p">) {
  const { formDescriptionId } = useFormField();

  return (
    <p
      data-slot="form-description"
      id={formDescriptionId}
      className={cn("text-muted-foreground text-sm", className)}
      {...props}
    />
  );
}

function FormMessage({ className, ...props }: React.ComponentProps<"p">) {
  const { error, formMessageId } = useFormField();
  const body = error ? String(error?.message ?? "") : props.children;

  if (!body) {
    return null;
  }

  return (
    <p
      data-slot="form-message"
      id={formMessageId}
      className={cn("text-destructive text-sm", className)}
      {...props}
    >
      {body}
    </p>
  );
}

export {
  useFormField,
  Form,
  FormItem,
  FormLabel,
  FormControl,
  FormDescription,
  FormMessage,
  FormField,
  RequiredFieldsProvider,
};
